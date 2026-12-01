package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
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
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The transactional steps of a transfer. None calls the custody vendor: TransferService does,
// between them, with no transaction open. A transfer settles and its result is written to the
// outbox in one commit.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferCommandHandler {

  private final TransferRepository repository;
  private final EventPublisher<TransferSettled> publisher;
  private final TransferClaim claim;
  private final Clock clock;

  // The transfer, recorded and claimed by this delivery when it is new; claimed again when it is
  // still in flight and no other delivery holds it (resumed); as it is when it has settled. A
  // reference reused for another transfer is refused, and one claimed by another delivery throws
  // a retryable TransferRaceException.
  @Transactional
  public RecordedTransfer record(RequestTransfer request) {
    var existing = repository.findByReference(request.idempotencyReference());
    if (existing.isEmpty()) {
      var created = repository.save(Transfer.createNew(request, clock, claim.duration()));
      log.info("Transfer requested transferId={} reference={} purpose={} exchangeId={} asset={} amount={}",
        created.publicId(), created.idempotencyReference(), created.purpose(), created.exchangeId(), created.asset(),
        created.amount().value().toPlainString());
      return new RecordedTransfer(created, false);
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
      return new RecordedTransfer(transfer, true);
    }
    if (transfer.isClaimedAt(clock.instant())) {
      throw TransferRaceException.inProgress(transfer.idempotencyReference());
    }
    log.info("Transfer in flight resumed transferId={} reference={}", transfer.publicId(),
      transfer.idempotencyReference());
    return new RecordedTransfer(repository.save(transfer.claim(clock, claim.duration())), true);
  }

  @Transactional
  public void complete(UUID publicId, SentTransfer sent) {
    settle(publicId, transfer -> transfer.complete(sent, clock));
  }

  @Transactional
  public void fail(UUID publicId, String reason) {
    settle(publicId, transfer -> transfer.fail(reason, clock));
  }

  // Holds the deposit a return will send back. Throws DepositReturnedException when another return
  // holds it; this transaction then rolls back, so the caller settles the transfer in a new one.
  @Transactional
  public void holdDeposit(UUID publicId) {
    var transfer = repository.findByPublicId(publicId)
      .orElseThrow(() -> new IllegalStateException("No transfer " + publicId));
    repository.save(transfer.holdDeposit());
  }

  // Lets the next delivery take the transfer at once, after a vendor call that did not settle it.
  @Transactional
  public void unclaim(UUID publicId) {
    repository.findByPublicId(publicId).filter(Transfer::isInFlight)
      .ifPresent(transfer -> repository.save(transfer.unclaim()));
  }

  private void settle(UUID publicId, Function<Transfer, TransferChangeResult> change) {
    var transfer = repository.findByPublicId(publicId)
      .orElseThrow(() -> new IllegalStateException("No transfer " + publicId));
    if (!transfer.isInFlight()) {
      log.info("Transfer already settled transferId={} status={}", publicId, transfer.getCurrentState());
      return;
    }
    var result = change.apply(transfer);
    var saved = repository.save(result.transfer());
    if (result.event() instanceof TransferSettled settled) {
      publisher.publish(settled);
    }
    if (saved.getCurrentState() == Transfer.Status.SEND_COMPLETED) {
      log.info("Transfer sent transferId={} reference={} exchangeId={} vendorTransferId={} transactionHash={}",
        saved.publicId(), saved.idempotencyReference(), saved.exchangeId(), saved.vendorTransferId(),
        saved.transactionHash());
    } else {
      log.warn("Transfer failed transferId={} reference={} exchangeId={} reason={}", saved.publicId(),
        saved.idempotencyReference(), saved.exchangeId(), saved.failureReason());
    }
  }

  // A transfer as record found it; resumed when it was recorded by an earlier delivery.
  public record RecordedTransfer(Transfer transfer, boolean resumed) {
  }
}
