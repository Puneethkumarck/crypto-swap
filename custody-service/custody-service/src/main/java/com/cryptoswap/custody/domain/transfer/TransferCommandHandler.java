package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.TransferNotFoundException;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.model.TransferChangeResult;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferClaim;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The transactional steps of a transfer. None calls the custody vendor: TransferService does,
// between them, with no transaction open. A step that changes a transfer this delivery holds is
// given the transfer as the delivery last saved it, so the save fails on its version when another
// delivery took the transfer since. A transfer settles and its result is written to the outbox in
// one commit.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferCommandHandler {

  private final TransferRepository repository;
  private final EventPublisher<TransferSettled> publisher;
  private final TransferClaim claim;
  private final Clock clock;

  // The transfer, recorded and claimed by this delivery when it is new; claimed again when it is
  // still in flight and no other delivery holds it; as it is when it has settled. A reference
  // reused for another transfer is refused, and one claimed by another delivery throws a retryable
  // TransferRaceException.
  @Transactional
  public Transfer record(RequestTransfer request) {
    var existing = repository.findByReference(request.idempotencyReference());
    if (existing.isEmpty()) {
      var created = repository.save(Transfer.createNew(request, clock, claim.duration()));
      log.info("Transfer requested transferId={} reference={} purpose={} exchangeId={} asset={} amount={} to={}",
        created.publicId(), created.idempotencyReference(), created.purpose(), created.exchangeId(), created.asset(),
        created.amount().value().toPlainString(), created.getCurrentState());
      return created;
    }
    var transfer = existing.get();
    if (!transfer.matches(request)) {
      log.error("Transfer reference reused for another transfer reference={} transferId={}",
        request.idempotencyReference(), transfer.publicId());
      throw IdempotencyException.referenceUsedForAnotherTransfer(request.idempotencyReference());
    }
    if (!transfer.isInFlight()) {
      log.info("Transfer already settled transferId={} reference={} status={}", transfer.publicId(),
        transfer.idempotencyReference(), transfer.getCurrentState());
      return transfer;
    }
    if (transfer.isClaimedAt(clock.instant())) {
      throw TransferRaceException.inProgress(transfer.idempotencyReference());
    }
    log.info("Transfer in flight resumed transferId={} reference={} sendAttempted={}", transfer.publicId(),
      transfer.idempotencyReference(), transfer.sendAttempted());
    return repository.save(transfer.claim(clock, claim.duration()).transfer());
  }

  // Settles the transfer as this delivery last saved it, so the save fails on its version when
  // another delivery took the claim since. A send the vendor accepted for a transfer already
  // published as failed is logged at ERROR: coins left custody after its failed result.
  @Transactional
  public void complete(Transfer held, SentTransfer sent) {
    settle(held, transfer -> transfer.complete(sent, clock), true);
  }

  @Transactional
  public void fail(Transfer held, String reason) {
    settle(held, transfer -> transfer.fail(reason, clock), false);
  }

  // Holds the deposit a return will send back. Throws DepositReturnedException when another return
  // holds it; this transaction then rolls back, so the caller settles the transfer in a new one.
  @Transactional
  public Transfer holdDeposit(Transfer held) {
    return repository.save(held.holdDeposit().transfer());
  }

  // Commits, just before the vendor is asked to send, that a send may be made, and claims the
  // transfer again for the whole send. From then on a refusal of a later send is not proof that
  // nothing was sent.
  @Transactional
  public Transfer recordSendAttempt(Transfer held) {
    var attempted = repository.save(held.recordSendAttempt(clock, claim.duration()).transfer());
    log.info("Transfer send attempted transferId={} reference={} sendAttemptedAt={} claimedUntil={}",
      attempted.publicId(), attempted.idempotencyReference(), attempted.sendAttemptedAt(), attempted.claimedUntil());
    return attempted;
  }

  // The vendor holds the send for an approval: it is never asked to send it again.
  @Transactional
  public Transfer recordAwaitingApproval(Transfer held, String approvalId) {
    var awaiting = repository.save(held.recordAwaitingApproval(approvalId).transfer());
    log.warn("Transfer send awaits an approval at the vendor transferId={} reference={} approvalId={}",
      awaiting.publicId(), awaiting.idempotencyReference(), approvalId);
    return awaiting;
  }

  // Lets the next delivery take the transfer at once, after a vendor call that did not settle it.
  // Only the claim this delivery holds is given up: one another delivery took since is left alone.
  // When the vendor did not take this delivery's send and no earlier one was attempted, the send
  // attempt is forgotten too, so the next delivery's send is a first attempt.
  @Transactional
  public void unclaim(Transfer held, boolean forgetSendAttempt) {
    repository.findByPublicId(held.publicId())
      .filter(Transfer::isInFlight)
      .filter(current -> Objects.equals(current.claimedUntil(), held.claimedUntil()))
      .ifPresent(current -> {
        var unclaimed = current.unclaim().transfer();
        repository.save(forgetSendAttempt ? unclaimed.forgetSendAttempt().transfer() : unclaimed);
      });
  }

  private void settle(Transfer held, Function<Transfer, TransferChangeResult> change, boolean sent) {
    var publicId = held.publicId();
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    if (!current.isInFlight()) {
      if (sent && current.getCurrentState() == Transfer.Status.SEND_FAILED) {
        log.error("Transfer sent by the vendor after its failed result was published transferId={} reference={} "
          + "exchangeId={}", publicId, current.idempotencyReference(), current.exchangeId());
      } else {
        log.info("Transfer already settled transferId={} status={}", publicId, current.getCurrentState());
      }
      return;
    }
    var from = current.getCurrentState();
    var result = change.apply(held);
    var saved = repository.save(result.transfer());
    if (result.event() instanceof TransferSettled settled) {
      publisher.publish(settled);
    }
    if (saved.getCurrentState() == Transfer.Status.SEND_COMPLETED) {
      log.info("Transfer sent transferId={} reference={} exchangeId={} from={} to={} vendorTransferId={} "
        + "transactionHash={}", saved.publicId(), saved.idempotencyReference(), saved.exchangeId(), from,
        saved.getCurrentState(), saved.vendorTransferId(), saved.transactionHash());
      if (saved.networkFee() == null) {
        // Published without a fee rather than held back: the coins have moved. #85 fills it in.
        log.warn("Transfer sent without a network fee from the vendor transferId={} reference={} vendorTransferId={}",
          saved.publicId(), saved.idempotencyReference(), saved.vendorTransferId());
      }
    } else {
      log.warn("Transfer failed transferId={} reference={} exchangeId={} from={} to={} reason={}", saved.publicId(),
        saved.idempotencyReference(), saved.exchangeId(), from, saved.getCurrentState(), saved.failureReason());
    }
  }
}
