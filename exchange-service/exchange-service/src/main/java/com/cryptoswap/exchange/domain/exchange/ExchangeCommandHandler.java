package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.DropFit;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.LateDepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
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
// Workflow (ADR-0024), and a Stage change with its event: a Status change, or a request to another service.
@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeCommandHandler {

  private final ExchangeRepository exchanges;
  private final EventPublisher<StateChangedEvent> eventPublisher;
  private final DepositWindow depositWindow;
  private final LateDepositWindow lateDepositWindow;
  private final RequiredConfirmations requiredConfirmations;
  private final PostingTimeout postingTimeout;
  private final ScreeningTimeout screeningTimeout;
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
    var exchange = find(exchangeId);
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

  // Applies custody-service's drop of a deposit's transfer the Exchange Workflow received (#76): an Exchange whose
  // deposit still gains confirmations forgets it and returns to Waiting, saved with its Status event. A drop of a
  // deposit that has its confirmations changes nothing and is logged at ERROR for an operator; any other drop is
  // logged and changes nothing, so running this again changes nothing. Returns how far the deposit has come. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public DepositProgress dropDeposit(UUID exchangeId, String transferId) {
    var exchange = find(exchangeId);
    var fit = exchange.dropFitOf(transferId);
    if (fit == DropFit.AFTER_CONFIRMATION) {
      logDroppedAfterConfirmation(exchange, transferId);
      return exchange.depositProgress();
    }
    var changes = stateUpdater.apply(exchange, exchange.dropSteps(transferId, clock));
    if (changes.isEmpty()) {
      log.info("Deposit drop changes nothing exchangeId={} transferId={} stage={} reason={}", exchangeId, transferId,
        exchange.getCurrentState(), fit);
      return exchange.depositProgress();
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    log.warn("Deposit dropped, the Exchange waits for a deposit again exchangeId={} transferId={}", exchangeId,
      transferId);
    return saved.depositProgress();
  }

  // A drop of a deposit that already has its confirmations: it may be in the Ledger and screened, so nothing is
  // changed and an operator decides (#76).
  private static void logDroppedAfterConfirmation(Exchange exchange, String transferId) {
    log.error("Deposit dropped after its confirmations, nothing changed, the Exchange waits for an operator "
      + "exchangeId={} transferId={} stage={}", exchange.publicId(), transferId, exchange.getCurrentState());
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

  // Requests the Posting of an Exchange's confirmed deposit in the Ledger (ADR-0024): the Stage change and the
  // request commit together through the outbox. Once requested it changes nothing, so the Activity can run again.
  // Returns what the Workflow waits for: the request's reference and the configured timeout. Throws
  // ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is retried, when
  // its deposit is not confirmed.
  @Transactional
  public ResultWait requestPosting(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED)) {
      log.info("Deposit Posting already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestPosting(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED), postingTimeout.duration());
  }

  // Applies ledger-service's result the Workflow received (ADR-0024): a recorded Posting completes the step, a
  // refused one fails it and the Exchange waits for an operator, which the ERROR line reports. A result that changes
  // nothing, such as one applied again, writes nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applyPosting(UUID exchangeId, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.postingSteps(outcome, clock));
    if (changes.isEmpty()) {
      log.info("Deposit Posting result changes nothing exchangeId={} outcome={} stage={}", exchangeId, outcome,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Deposit Posting refused, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED));
      return;
    }
    log.info("Deposit Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

  // No Posting result came in time (ADR-0024): the step fails and the Exchange waits for an operator, which the
  // ERROR line reports. A result applied in between, or a failure recorded already, leaves the Exchange as it is.
  // Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void postingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.DEPOSIT_POSTING_TRIGGERED) {
      log.info("Deposit Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Deposit Posting timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED));
  }

  // Requests the screening of an Exchange's recorded deposit (ADR-0024): the Stage change and the request commit
  // together through the outbox. Once requested it changes nothing, so the Activity can run again. Returns what the
  // Workflow waits for: the request's reference and the configured timeout. Throws ExchangeNotFoundException when no
  // Exchange has the ID, and ExchangeStateMachineException, which is retried, when its Posting is not completed.
  @Transactional
  public ResultWait requestScreening(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED)) {
      log.info("Deposit screening already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestScreening(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED),
      screeningTimeout.duration());
  }

  // Applies the screening decision the Workflow received (ADR-0024): the Exchange takes the decision's steps through
  // the state updater, is saved once, and each change's event is published in order. Once the Exchange has left the
  // screening step it changes nothing, so a decision applied again writes nothing. Throws ExchangeNotFoundException
  // when no Exchange has the ID.
  @Transactional
  public void applyScreening(UUID exchangeId, ScreeningDecision decision) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.screeningSteps(decision, clock));
    if (changes.isEmpty()) {
      log.info("Deposit screening decision changes nothing exchangeId={} decision={} stage={}", exchangeId, decision,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    log.info("Deposit screening decision applied exchangeId={} decision={}", exchangeId, decision);
  }

  // No screening decision came in time (ADR-0024): the step fails and the Exchange waits for an operator, which the
  // ERROR line reports. A decision applied in between, or a timeout recorded already, leaves the Exchange as it is.
  // Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void screeningTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED) {
      log.info("Deposit screening timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failScreening(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Deposit screening timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED));
  }

  private Exchange find(UUID exchangeId) {
    return exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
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
