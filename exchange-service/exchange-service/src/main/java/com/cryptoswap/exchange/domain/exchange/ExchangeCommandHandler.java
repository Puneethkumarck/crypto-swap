package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.LateDepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Records Exchanges and their changes. Each change commits with the outbox entries it publishes: a created
// Exchange with the entry that starts its Workflow, so an Exchange whose record committed always gets its
// Workflow (ADR-0024), and a Stage change with its Status event.
@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeCommandHandler {

  private final ExchangeRepository exchanges;
  private final EventPublisher<StateChangedEvent> eventPublisher;
  private final DepositWindow depositWindow;
  private final LateDepositWindow lateDepositWindow;
  private final RequiredConfirmations requiredConfirmations;
  private final ExchangeStateUpdater stateUpdater;
  private final Clock clock;

  // Throws ExchangeAlreadyExistsException when a concurrent creation with the same key recorded it first.
  @Transactional
  public Exchange create(NewExchange created) {
    var change = Exchange.createNew(created, depositWindow, clock);
    var saved = exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    return saved;
  }

  // Applies a deposit the Exchange Workflow received (ADR-0024): the Exchange takes the deposit's steps through the
  // state updater, is saved once, after its last change, and each change's event is published in order. A deposit
  // that changes nothing is logged and nothing is written, so running this again with the same deposit changes
  // nothing. Returns how far the deposit has come. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public DepositProgress recordDeposit(UUID exchangeId, SeenDeposit seen) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    var changes = stateUpdater.apply(exchange, exchange.depositSteps(seen, requiredConfirmations, clock));
    if (changes.isEmpty()) {
      logUnchanged(exchange, seen);
      return exchange.depositProgress();
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    log.info("Deposit recorded exchangeId={} transferId={} confirmations={} stage={}", exchangeId,
      seen.transferId(), seen.confirmations(), saved.getCurrentState());
    return saved.depositProgress();
  }

  // Expires an Exchange whose deposit deadline passed (ADR-0024): a Waiting Exchange moves to Expired and is saved
  // with its Status event, at the clock's time. On any other Stage it logs and writes nothing, so running this again,
  // or after a deposit, changes nothing. Returns when the late-deposit window ends. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public Instant expire(UUID exchangeId) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    var changes = stateUpdater.apply(exchange, exchange.expirySteps(clock));
    if (changes.isEmpty()) {
      log.info("Expiry changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      exchanges.save(changes.getLast().exchange());
      changes.forEach(change -> eventPublisher.publish(change.event()));
      logStageChanges(exchange, changes);
    }
    return exchange.lateDepositDeadline(lateDepositWindow);
  }

  // Logs every Stage change with its from and to, so the lifecycle can be rebuilt from the logs.
  private static void logStageChanges(Exchange before, List<ExchangeChangeResult> changes) {
    var from = before.getCurrentState();
    for (var change : changes) {
      var to = change.exchange().getCurrentState();
      if (to != from) {
        log.info("Exchange Stage changed exchangeId={} from={} to={}", before.publicId(), from, to);
      }
      from = to;
    }
  }

  private static void logUnchanged(Exchange exchange, SeenDeposit seen) {
    var fit = exchange.fitOf(seen);
    if (fit.isIrregular()) {
      // TODO(#39): send the Exchange to Verifying.
      log.warn("Irregular deposit left for an operator exchangeId={} transferId={} asset={} reason={}",
        exchange.publicId(), seen.transferId(), seen.amount().asset(), fit);
      return;
    }
    log.info("Deposit changes nothing exchangeId={} transferId={} confirmations={} reason={}", exchange.publicId(),
      seen.transferId(), seen.confirmations(), fit);
  }
}
