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

@Slf4j
@Service
@RequiredArgsConstructor
public class TransferCommandHandler {

  private final TransferRepository repository;
  private final EventPublisher<TransferSettled> publisher;
  private final TransferClaim claim;
  private final Clock clock;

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

  @Transactional
  public void accept(Transfer held, SentTransfer sent) {
    settle(held, transfer -> transfer.report(sent, clock), true);
  }

  @Transactional
  public void fail(Transfer held, String reason) {
    settle(held, transfer -> transfer.fail(reason, clock), false);
  }

  @Transactional
  public void report(UUID publicId, String sendId, @Nullable String sendHash, VendorSend report) {
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    var notYetSettled = current.awaitsSend() || current.isAccepted();
    switch (report) {
      case VendorSend.Sent sent when notYetSettled -> {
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

  @Transactional
  public boolean alertOverdue(UUID publicId) {
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    if (!isAcceptedAndUnalerted(current)) {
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

  @Transactional
  public void countFailedOverdueAlert(UUID publicId, int maxAttempts) {
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    if (!isAcceptedAndUnalerted(current)) {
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

  private static boolean isAcceptedAndUnalerted(Transfer transfer) {
    return transfer.isAccepted() && transfer.overdueAlertedAt() == null;
  }

  @Transactional
  public Transfer holdDeposit(Transfer held) {
    return repository.save(held.holdDeposit().transfer());
  }

  @Transactional
  public Transfer recordSendAttempt(Transfer held) {
    var attempted = repository.save(held.recordSendAttempt(clock, claim.duration()).transfer());
    log.info("Transfer send attempted transferId={} reference={} sendAttemptedAt={} claimedUntil={}",
      attempted.publicId(), attempted.idempotencyReference(), attempted.sendAttemptedAt(), attempted.claimedUntil());
    return attempted;
  }

  @Transactional
  public Transfer recordAwaitingApproval(Transfer held, String approvalId) {
    var awaiting = repository.save(held.recordAwaitingApproval(approvalId).transfer());
    log.warn("Transfer send awaits an approval at the vendor transferId={} reference={} approvalId={}",
      awaiting.publicId(), awaiting.idempotencyReference(), approvalId);
    return awaiting;
  }

  @Transactional
  public void unclaim(Transfer held, boolean forgetSendAttempt) {
    repository.findByPublicId(held.publicId())
      .filter(Transfer::awaitsSend)
      .filter(current -> isStillClaimedBy(current, held))
      .ifPresent(current -> {
        var unclaimed = current.unclaim().transfer();
        repository.save(forgetSendAttempt ? unclaimed.forgetSendAttempt().transfer() : unclaimed);
      });
  }

  private static boolean isStillClaimedBy(Transfer current, Transfer held) {
    return Objects.equals(current.claimedUntil(), held.claimedUntil());
  }

  private void settle(Transfer held, Function<Transfer, TransferChangeResult> change, boolean sendAccepted) {
    var publicId = held.publicId();
    var current = repository.findByPublicId(publicId).orElseThrow(() -> TransferNotFoundException.of(publicId));
    if (!current.awaitsSend()) {
      if (sendAccepted && current.isFailed()) {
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
