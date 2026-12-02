package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.exceptions.TransferNotFoundException;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.model.TransferChangeResult;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferClaim;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.events.RequestTransfer;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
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
    if (!transfer.awaitsSend()) {
      log.info("Transfer already answered by the vendor transferId={} reference={} status={}", transfer.publicId(),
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

  // Records the vendor's answer to this delivery's send or look-up on the transfer as this delivery
  // last saved it, so the save fails on its version when another delivery took the claim since: the
  // send accepted, and completed too when the vendor reports it confirmed already. A transfer a
  // webhook took from the vendor meanwhile is left as it is. A send the vendor accepted for a
  // transfer already published as failed is logged at ERROR: coins left custody after its failed
  // result.
  @Transactional
  public void accept(Transfer held, SentTransfer sent) {
    settle(held, transfer -> transfer.report(sent, clock), true);
  }

  @Transactional
  public void fail(Transfer held, String reason) {
    settle(held, transfer -> transfer.fail(reason, clock), false);
  }

  // Records what the vendor reports about the transfer's send, in a webhook about the vendor's send
  // sendId (hash sendHash), on the transfer as it is now, saved under its version: a webhook takes
  // no claim, so a delivery that holds one finds its own save refused and tries again. Sent accepts
  // or completes it, or records the transfer that replaced its send; MovedNoCoins fails it, on
  // chain once it was accepted, and then only when sendId or sendHash names the send it records: a
  // send it no longer records was replaced, and the replacement may still confirm. Once its result
  // is published nothing more is, and a report that contradicts the result is logged at ERROR for
  // an operator, as are a replaced send whose replacement cannot be read and a dead send the
  // transfer no longer records.
  @Transactional
  public void report(UUID publicId, String sendId, @Nullable String sendHash, VendorSend report) {
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    var open = current.awaitsSend() || current.isAccepted();
    switch (report) {
      case VendorSend.Sent sent when open -> {
        var result = current.report(sent.transfer(), clock);
        if (result.transfer().equals(current)) {
          log.info("Transfer reported again as it is transferId={} status={}", publicId, current.getCurrentState());
          return;
        }
        save(current, result);
      }
      case VendorSend.Sent sent when current.isFailed() -> log.error("Transfer sent by the vendor after its failed "
        + "result was published transferId={} reference={} exchangeId={} vendorTransferId={}", publicId,
        current.idempotencyReference(), current.exchangeId(), sent.transfer().vendorTransferId());
      case VendorSend.Sent sent -> log.info("Transfer already completed transferId={} vendorTransferId={} "
        + "confirmed={}", publicId, sent.transfer().vendorTransferId(), sent.transfer().confirmed());
      case VendorSend.MovedNoCoins dead when current.awaitsSend() -> {
        log.error("Transfer sent by the vendor moved no coins transferId={} reference={} reason={}", publicId,
          current.idempotencyReference(), dead.reason());
        save(current, current.fail(dead.reason(), clock));
      }
      case VendorSend.MovedNoCoins dead when current.isAccepted() && current.recordedSend(sendId, sendHash) ->
        save(current, current.failOnChain(dead.reason(), clock));
      case VendorSend.MovedNoCoins dead when current.isAccepted() -> log.error("Transfer reported moved no coins "
        + "under a send it no longer records; it is left as it is for an operator transferId={} reference={} "
        + "vendorTransferId={} reportedTransferId={} reason={}", publicId, current.idempotencyReference(),
        current.vendorTransferId(), sendId, dead.reason());
      case VendorSend.MovedNoCoins dead when !current.isFailed() -> log.error("Transfer undone on chain after its "
        + "completed result was published; nothing more is published, an operator must check it transferId={} "
        + "reference={} exchangeId={} vendorTransferId={} reason={}", publicId, current.idempotencyReference(),
        current.exchangeId(), current.vendorTransferId(), dead.reason());
      case VendorSend.MovedNoCoins dead -> log.info("Transfer already failed transferId={} reason={}", publicId,
        dead.reason());
      case VendorSend.ReplacedUnresolved replaced when current.isFailed() -> log.info("Transfer already failed; "
        + "the replacement of its send cannot be read transferId={} reason={}", publicId, replaced.reason());
      case VendorSend.ReplacedUnresolved replaced -> log.error("Transfer send replaced by a transfer that cannot be "
        + "read; it is left as it is for an operator transferId={} reference={} status={} reason={}", publicId,
        current.idempotencyReference(), current.getCurrentState(), replaced.reason());
      case VendorSend.Refused refused -> log.warn("Transfer reported refused by a webhook; ignored transferId={}",
        publicId);
      case VendorSend.RefusedUnderItsKey refused -> log.warn("Transfer reported refused by a webhook; ignored "
        + "transferId={}", publicId);
      case VendorSend.AwaitingApproval awaiting -> log.warn("Transfer reported awaiting approval by a webhook; "
        + "ignored transferId={}", publicId);
    }
  }

  // Records that an operator was alerted that the accepted send has not confirmed in time, and
  // alerts: an ERROR, logged once the record is saved. The transfer is read as it is now, so one
  // a webhook settled, or another run alerted on, since the job read it is left alone. Whether it
  // alerted.
  @Transactional
  public boolean alertOverdue(UUID publicId) {
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    if (!current.isAccepted() || current.overdueAlertedAt() != null) {
      log.info("Transfer no longer overdue for its confirmation transferId={} status={}", publicId,
        current.getCurrentState());
      return false;
    }
    var saved = repository.save(current.markOverdueAlerted(clock).transfer());
    log.error("Transfer accepted by the vendor has not confirmed on chain in time; it stays in flight, an operator "
      + "must check it transferId={} reference={} exchangeId={} vendorTransferId={} transactionHash={} "
      + "acceptedAt={}", saved.publicId(), saved.idempotencyReference(), saved.exchangeId(), saved.vendorTransferId(),
      saved.transactionHash(), saved.acceptedAt());
    return true;
  }

  // Counts a failed attempt to record the overdue alert on a transfer still accepted. At
  // maxAttempts the job gives the alert up, and this ERROR is the operator's alert instead.
  @Transactional
  public void countFailedOverdueAlert(UUID publicId, int maxAttempts) {
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    if (!current.isAccepted() || current.overdueAlertedAt() != null) {
      return;
    }
    var saved = repository.save(current.countFailedOverdueAlert().transfer());
    if (saved.overdueAlertGivenUp(maxAttempts)) {
      log.error("Transfer accepted by the vendor has not confirmed on chain in time, and its alert could not be "
        + "recorded; the job alerts on it no more, an operator must check it transferId={} reference={} "
        + "exchangeId={} vendorTransferId={} attempts={}", saved.publicId(), saved.idempotencyReference(),
        saved.exchangeId(), saved.vendorTransferId(), saved.overdueAlertAttempts());
    }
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
      .filter(Transfer::awaitsSend)
      .filter(current -> Objects.equals(current.claimedUntil(), held.claimedUntil()))
      .ifPresent(current -> {
        var unclaimed = current.unclaim().transfer();
        repository.save(forgetSendAttempt ? unclaimed.forgetSendAttempt().transfer() : unclaimed);
      });
  }

  private void settle(Transfer held, Function<Transfer, TransferChangeResult> change, boolean sent) {
    var publicId = held.publicId();
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    if (!current.awaitsSend()) {
      if (sent && current.isFailed()) {
        log.error("Transfer sent by the vendor after its failed result was published transferId={} reference={} "
          + "exchangeId={}", publicId, current.idempotencyReference(), current.exchangeId());
      } else {
        log.info("Transfer already answered by the vendor transferId={} status={}", publicId,
          current.getCurrentState());
      }
      return;
    }
    save(current, change.apply(held));
  }

  // Saves the change and publishes its event in the same commit, logging the transition.
  private Transfer save(Transfer before, TransferChangeResult result) {
    var saved = repository.save(result.transfer());
    if (result.event() instanceof TransferSettled settled) {
      publisher.publish(settled);
    }
    var from = before.getCurrentState();
    var to = saved.getCurrentState();
    if (from == to) {
      log.warn("Transfer send replaced; the transfer that replaced it is recorded transferId={} reference={} "
        + "vendorTransferId={} transactionHash={}", saved.publicId(), saved.idempotencyReference(),
        saved.vendorTransferId(), saved.transactionHash());
      return saved;
    }
    switch (to) {
      case SEND_COMPLETED -> log.info("Transfer accepted by the vendor, waiting for its confirmation transferId={} "
        + "reference={} exchangeId={} from={} to={} vendorTransferId={} transactionHash={}", saved.publicId(),
        saved.idempotencyReference(), saved.exchangeId(), from, to, saved.vendorTransferId(),
        saved.transactionHash());
      case CONFIRMATION_COMPLETED -> {
        log.info("Transfer confirmed on chain transferId={} reference={} exchangeId={} from={} to={} "
          + "vendorTransferId={} transactionHash={}", saved.publicId(), saved.idempotencyReference(),
          saved.exchangeId(), from, to, saved.vendorTransferId(), saved.transactionHash());
        if (saved.networkFee() == null) {
          // Published without a fee rather than held back: the coins have moved.
          log.warn("Transfer confirmed without a network fee from the vendor transferId={} reference={} "
            + "vendorTransferId={}", saved.publicId(), saved.idempotencyReference(), saved.vendorTransferId());
        }
      }
      case CONFIRMATION_FAILED -> log.error("Transfer accepted by the vendor failed on chain; an operator must check "
        + "it transferId={} reference={} exchangeId={} from={} to={} vendorTransferId={} reason={}",
        saved.publicId(), saved.idempotencyReference(), saved.exchangeId(), from, to, saved.vendorTransferId(),
        saved.failureReason());
      case SEND_FAILED -> log.warn("Transfer failed transferId={} reference={} exchangeId={} from={} to={} reason={}",
        saved.publicId(), saved.idempotencyReference(), saved.exchangeId(), from, to, saved.failureReason());
      case SEND_TRIGGERED -> log.info("Transfer changed transferId={} status={}", saved.publicId(), to);
    }
    return saved;
  }
}
