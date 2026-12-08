package com.cryptoswap.venue.domain.depositwatch;

import com.cryptoswap.venue.domain.EventHandler;
import com.cryptoswap.venue.domain.EventPublisher;
import com.cryptoswap.venue.domain.depositwatch.model.DepositWatchChangeResult;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchLimits;
import com.cryptoswap.venue.domain.depositwatch.model.events.WatchDeposit;
import com.cryptoswap.venue.domain.exceptions.IdempotencyException;
import com.cryptoswap.venue.domain.exceptions.UnusableCreditException;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepositWatchCommandHandler implements EventHandler<WatchDeposit> {

  static final String UNUSABLE_CREDIT = "The Venue's answers about the deposit could not be used";

  private final DepositWatchRepository repository;
  private final EventPublisher<StateChangedEvent> publisher;
  private final DepositWatchLimits limits;
  private final Clock clock;

  @Override
  @Transactional
  public void handle(WatchDeposit request) {
    var existing = repository.findByReference(request.idempotencyReference());
    if (existing.isPresent()) {
      var watch = existing.get();
      if (!watch.watches(request)) {
        throw IdempotencyException.referenceUsedForAnotherDeposit(request);
      }
      log.info("Deposit watch already recorded watchId={} exchangeId={} reference={} status={}", watch.publicId(),
        watch.exchangeId(), watch.idempotencyReference(), watch.getCurrentState());
      return;
    }
    var watch = repository.save(DepositWatch.createNew(request, clock));
    log.info("Deposit watch opened watchId={} exchangeId={} reference={} asset={} transactionHash={}", watch.publicId(),
      watch.exchangeId(), watch.idempotencyReference(), watch.asset(), watch.transactionHash());
  }

  @Transactional
  public void credit(UUID watchId, BigDecimal creditedAmount) {
    var found = repository.findById(watchId).filter(DepositWatch::isWatching);
    if (found.isEmpty()) {
      return;
    }
    var watch = found.get();
    DepositWatchChangeResult result;
    try {
      result = watch.credit(creditedAmount, clock);
    } catch (UnusableCreditException e) {
      recordFailedCheck(watch, String.valueOf(e.getMessage()));
      return;
    }
    var saved = repository.save(result.depositWatch());
    publisher.publish(result.event());
    log.info("Deposit credited on the Venue watchId={} exchangeId={} reference={} amount={} asset={}", saved.publicId(),
      saved.exchangeId(), saved.idempotencyReference(), creditedAmount.toPlainString(), saved.asset());
  }

  @Transactional
  public void recordFailedCheck(UUID watchId, String detail) {
    repository.findById(watchId).filter(DepositWatch::isWatching).ifPresent(watch -> recordFailedCheck(watch, detail));
  }

  private void recordFailedCheck(DepositWatch watch, String detail) {
    var result = watch.recordFailedCheck(limits.maxFailedChecks(), UNUSABLE_CREDIT, clock);
    var checked = repository.save(result.depositWatch());
    publisher.publish(result.event());
    if (checked.isWatching()) {
      log.warn("Deposit watch check failed watchId={} exchangeId={} failedChecks={} reason={}", checked.publicId(),
        checked.exchangeId(), checked.failedChecks(), detail);
    } else {
      log.error("Deposit watch failed and is no longer polled watchId={} exchangeId={} failedChecks={} reason={}",
        checked.publicId(), checked.exchangeId(), checked.failedChecks(), detail);
    }
  }
}
