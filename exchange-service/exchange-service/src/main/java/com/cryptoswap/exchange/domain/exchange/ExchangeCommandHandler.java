package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeChangeResult;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressCooldown;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.DropFit;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveDelay;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.LateDepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderCap;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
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
  private final SweepTimeout sweepTimeout;
  private final VenueCreditTimeout venueCreditTimeout;
  private final VenueOrderTimeout venueOrderTimeout;
  private final VenueOrderCap venueOrderCap;
  private final PayoutTimeout payoutTimeout;
  private final RefundTimeout refundTimeout;
  private final ApprovalTimeout approvalTimeout;
  private final AddressCooldown addressCooldown;
  private final HoldingMoveDelay holdingMoveDelay;
  private final Margin margin;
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

  // What the Workflow waits for once the sweep is requested: custody-service's result under the sweep's reference,
  // for at most the configured timeout.
  public ResultWait sweepWait(Exchange exchange) {
    return new ResultWait(exchange.referenceOf(Exchange.Stage.SWEEP_TRIGGERED), sweepTimeout.duration());
  }

  // Requests the sweep of an Exchange's clear deposit to the Venue's funding address (ADR-0002, ADR-0024): the move
  // to Exchanging with its Status change, the sweep transfer and the transfer request commit together through the
  // outbox. Once requested it changes nothing, so the Activity can run again. Returns what the Workflow waits for.
  // Throws ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is
  // retried, when its screening has not completed.
  @Transactional
  public ResultWait requestSweep(UUID exchangeId, String fundingAddress) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.SWEEP_TRIGGERED)) {
      log.info("Sweep already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var changes = stateUpdater.apply(exchange, exchange.sweepSteps(fundingAddress, clock));
      exchanges.save(changes.getLast().exchange());
      changes.forEach(change -> eventPublisher.publish(change.event()));
      logStageChanges(exchange, changes);
    }
    return sweepWait(exchange);
  }

  // The Activity that requests the sweep failed for good, its cause given (ADR-0024). When the sweep was requested
  // after all, by an attempt that committed before a later one failed, nothing changes and the sweep's wait is
  // returned, so the Workflow waits for its result. Otherwise a screened Exchange, or one the Guest approved in
  // Awaiting Approval (#32), stops for an operator in the sweep's failed Stage, with no sweep transfer, which the ERROR
  // line reports, and nothing is returned; once stopped it changes nothing. Throws ExchangeNotFoundException when no
  // Exchange has the ID.
  @Transactional
  public Optional<ResultWait> sweepUnrequested(UUID exchangeId, String cause) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.SWEEP_TRIGGERED)) {
      log.info("Sweep already requested, its result is awaited exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return Optional.of(sweepWait(exchange));
    }
    if (exchange.getCurrentState() != Exchange.Stage.DEPOSIT_SCREENING_COMPLETED
      && !answeredWith(exchange, ApprovalAnswer.APPROVED)) {
      log.info("Unrequested sweep changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return Optional.empty();
    }
    var change = exchange.failSweepRequest(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Sweep could not be requested, the Exchange waits for an operator exchangeId={} cause={}", exchangeId,
      cause);
    return Optional.empty();
  }

  // Applies custody-service's result for the sweep that the Workflow received (ADR-0024): a completed sweep records
  // its hash and fee and completes the step; a failed one is recorded and fails the step, and the Exchange waits for
  // an operator, which the ERROR line reports. A result that changes nothing, such as one applied again, writes
  // nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applySweep(UUID exchangeId, TransferResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.sweepResultSteps(result, clock));
    if (changes.isEmpty()) {
      log.info("Sweep result changes nothing exchangeId={} outcome={} stage={}", exchangeId, result.outcome(),
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (result.outcome() == TransferOutcome.FAILED) {
      log.error("Sweep failed, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.SWEEP_TRIGGERED));
      return;
    }
    log.info("Sweep result applied exchangeId={} outcome={} transactionHash={}", exchangeId, result.outcome(),
      result.transactionHash());
  }

  // No sweep result came in time (ADR-0024): the step fails and the Exchange waits for an operator, which the ERROR
  // line reports. A result applied in between, or a timeout recorded already, leaves the Exchange as it is. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void sweepTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.SWEEP_TRIGGERED) {
      log.info("Sweep timeout changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    var change = exchange.failSweep(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Sweep timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.SWEEP_TRIGGERED));
  }

  // Asks venue-service to report the Venue's credit of the completed sweep (ADR-0024): the Stage change and the watch
  // request commit together through the outbox. Once requested it changes nothing. Returns what the Workflow waits
  // for. Throws ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is
  // retried, when its sweep has not completed.
  @Transactional
  public ResultWait requestVenueCredit(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.VENUE_CREDIT_TRIGGERED)) {
      log.info("Venue credit already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestVenueCredit(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.VENUE_CREDIT_TRIGGERED),
      venueCreditTimeout.duration());
  }

  // Applies venue-service's report that the Venue credited the sweep (ADR-0024): the step completes. Once completed it
  // writes nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applyVenueCredit(UUID exchangeId) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.venueCreditSteps(clock));
    if (changes.isEmpty()) {
      log.info("Venue credit changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    log.info("Venue credit applied exchangeId={}", exchangeId);
  }

  // No credit was reported in time (ADR-0024): the step fails and the Exchange waits for an operator, which the ERROR
  // line reports. A credit applied in between, or a timeout recorded already, leaves the Exchange as it is. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void venueCreditTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.VENUE_CREDIT_TRIGGERED) {
      log.info("Venue credit timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failVenueCredit(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Venue credit timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.VENUE_CREDIT_TRIGGERED));
  }

  // Requests the Posting of the credited sweep in the Ledger (ADR-0024): the Stage change and the request commit
  // together through the outbox. Once requested it changes nothing. Returns what the Workflow waits for: the
  // request's reference and the Posting timeout. Throws ExchangeNotFoundException when no Exchange has the ID, and
  // ExchangeStateMachineException, which is retried, when the Venue's credit has not completed.
  @Transactional
  public ResultWait requestSweepPosting(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.SWEEP_POSTING_TRIGGERED)) {
      log.info("Sweep Posting already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestSweepPosting(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.SWEEP_POSTING_TRIGGERED), postingTimeout.duration());
  }

  // Applies ledger-service's result for the sweep Posting (ADR-0024), as applyPosting does for the deposit's: recorded
  // completes the step, refused fails it and the Exchange waits for an operator. A result that changes nothing writes
  // nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applySweepPosting(UUID exchangeId, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.sweepPostingSteps(outcome, clock));
    if (changes.isEmpty()) {
      log.info("Sweep Posting result changes nothing exchangeId={} outcome={} stage={}", exchangeId, outcome,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Sweep Posting refused, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.SWEEP_POSTING_TRIGGERED));
      return;
    }
    log.info("Sweep Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

  // No sweep Posting result came in time (ADR-0024): the step fails and the Exchange waits for an operator, which the
  // ERROR line reports. A result applied in between, or a failure recorded already, leaves the Exchange as it is.
  // Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void sweepPostingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.SWEEP_POSTING_TRIGGERED) {
      log.info("Sweep Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failSweepPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Sweep Posting timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.SWEEP_POSTING_TRIGGERED));
  }

  // Requests Venue Order number n, counted from 1 (#26): the order is recorded and the request to venue-service commits
  // with it through the outbox. Once order n is recorded it changes nothing. Past the cap of Venue Orders the Exchange
  // stops for an operator instead, which the ERROR line reports, once. Returns what the Workflow waits for, or null
  // at the cap. Throws ExchangeNotFoundException when no Exchange has the ID, and IllegalStateException, which is
  // retried, when the Exchange is not at the point order n follows.
  @Transactional
  public @Nullable ResultWait requestVenueOrder(UUID exchangeId, int number) {
    var exchange = find(exchangeId);
    var recorded = exchange.venueOrder(number);
    if (recorded.isPresent()) {
      log.info("Venue Order already requested exchangeId={} number={} stage={}", exchangeId, number,
        exchange.getCurrentState());
      return new ResultWait(recorded.get().reference(), venueOrderTimeout.duration());
    }
    if (!venueOrderCap.allows(number)) {
      stopAtVenueOrderCap(exchange, number);
      return null;
    }
    var changes = stateUpdater.apply(exchange, exchange.venueOrderSteps(number, clock));
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    var order = Objects.requireNonNull(saved.lastVenueOrder());
    log.info("Venue Order requested exchangeId={} number={} reference={} amount={}", exchangeId, number,
      order.reference(), order.amount());
    return new ResultWait(order.reference(), venueOrderTimeout.duration());
  }

  private void stopAtVenueOrderCap(Exchange exchange, int number) {
    if (exchange.getCurrentState() == Exchange.Stage.VENUE_ORDER_FAILED) {
      log.info("Venue Order cap already reached exchangeId={} number={}", exchange.publicId(), number);
      return;
    }
    var change = exchange.stopAtVenueOrderCap(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Venue Order cap reached, the Exchange waits for an operator exchangeId={} cap={} tradableRemainder={}",
      exchange.publicId(), venueOrderCap.max(),
      Objects.requireNonNull(exchange.lastVenueOrder()).tradableRemainder());
  }

  // Applies venue-service's result for Venue Order number n (#26): the result is recorded on the order, a completed
  // order completes the step and a failed one fails it, so the Exchange waits for an operator, which the ERROR line
  // reports. A result that changes nothing writes nothing. Returns what follows the order, from what is recorded, so
  // running this again answers the same. Throws ExchangeNotFoundException when no Exchange has the ID, and
  // IllegalStateException when order n has neither settled nor waits for its result.
  @Transactional
  public ConversionStep applyVenueOrder(UUID exchangeId, int number, VenueOrderResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.venueOrderResultSteps(number, result, clock));
    if (changes.isEmpty()) {
      log.info("Venue Order result changes nothing exchangeId={} number={} outcome={} stage={}", exchangeId, number,
        result.outcome(), exchange.getCurrentState());
      return stepAfter(exchange, number);
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (result.outcome() == VenueOrderOutcome.FAILED) {
      log.error("Venue Order failed, the Exchange waits for an operator exchangeId={} number={} reason={}",
        exchangeId, number, result.failureReason());
    } else {
      log.info("Venue Order result applied exchangeId={} number={} sold={} tradableRemainder={}", exchangeId, number,
        result.sold(), result.tradableRemainder());
    }
    return stepAfter(saved, number);
  }

  private static ConversionStep stepAfter(Exchange exchange, int number) {
    return exchange.venueOrder(number)
      .orElseThrow(() -> new IllegalStateException("Exchange %s has no Venue Order %d".formatted(exchange.publicId(),
        number)))
      .step();
  }

  // No result for Venue Order number n came in time (ADR-0024): the step fails and the Exchange waits for an operator,
  // which the ERROR line reports. A result applied in between, or a timeout recorded already, leaves the Exchange as it
  // is. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void venueOrderTimedOut(UUID exchangeId, int number) {
    var exchange = find(exchangeId);
    if (!exchange.awaitsVenueOrder(number) || exchange.getCurrentState() != Exchange.Stage.VENUE_ORDER_TRIGGERED) {
      log.info("Venue Order timeout changes nothing exchangeId={} number={} stage={}", exchangeId, number,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failVenueOrder(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Venue Order timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.VENUE_ORDER_TRIGGERED, number));
  }

  // Requests the Posting of completed Venue Order number n in the Ledger (#26): its fill, fee and leftover. The Stage
  // change and the request commit together through the outbox. Once requested it changes nothing. Returns what the
  // Workflow waits for. Throws ExchangeNotFoundException when no Exchange has the ID, and IllegalStateException, which
  // is retried, when order n is not the last, completed with something to record.
  @Transactional
  public ResultWait requestVenueOrderPosting(UUID exchangeId, int number) {
    var exchange = find(exchangeId);
    if (exchange.hasRequestedVenueOrderPosting(number)) {
      log.info("Venue Order Posting already requested exchangeId={} number={} stage={}", exchangeId, number,
        exchange.getCurrentState());
    } else {
      var change = exchange.requestVenueOrderPosting(number, clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, number),
      postingTimeout.duration());
  }

  // Applies ledger-service's result for Venue Order number n's Posting (#26), as applyPosting does for the deposit's:
  // recorded completes the step, refused fails it and the Exchange waits for an operator. A result that changes
  // nothing writes nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applyVenueOrderPosting(UUID exchangeId, int number, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.venueOrderPostingSteps(number, outcome, clock));
    if (changes.isEmpty()) {
      log.info("Venue Order Posting result changes nothing exchangeId={} number={} outcome={} stage={}", exchangeId,
        number, outcome, exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Venue Order Posting refused, the Exchange waits for an operator exchangeId={} reference={}",
        exchangeId, exchange.referenceOf(Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, number));
      return;
    }
    log.info("Venue Order Posting result applied exchangeId={} number={} outcome={}", exchangeId, number, outcome);
  }

  // No result for Venue Order number n's Posting came in time (ADR-0024): the step fails and the Exchange waits for an
  // operator, which the ERROR line reports. A result applied in between, or a failure recorded already, leaves the
  // Exchange as it is. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void venueOrderPostingTimedOut(UUID exchangeId, int number) {
    var exchange = find(exchangeId);
    var last = exchange.lastVenueOrder();
    if (last == null || last.number() != number
      || exchange.getCurrentState() != Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED) {
      log.info("Venue Order Posting timeout changes nothing exchangeId={} number={} stage={}", exchangeId, number,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failVenueOrderPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Venue Order Posting timed out, the Exchange waits for an operator exchangeId={} reference={}",
      exchangeId, exchange.referenceOf(Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED, number));
  }

  // Requests the payout once the conversion has ended (#28): the move to Sending with its Status change, the payout
  // transfer of the net proceeds less the Margin and the withdrawal request to venue-service commit together through
  // the outbox. Once requested it changes nothing, so the Activity can run again. When there is nothing to pay out the
  // Exchange stops for an operator in the payout's failed Stage instead, which the ERROR line reports, once. Returns
  // what the Workflow waits for, or null once stopped. Throws ExchangeNotFoundException when no Exchange has the ID,
  // and IllegalStateException, which is retried, before the conversion has ended.
  @Transactional
  public @Nullable ResultWait requestPayout(UUID exchangeId) {
    var exchange = find(exchangeId);
    var requested = exchange.payout();
    if (requested != null) {
      log.info("Payout already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return new ResultWait(requested.reference(), payoutTimeout.duration());
    }
    if (exchange.getCurrentState() == Exchange.Stage.PAYOUT_FAILED) {
      log.info("Payout already stopped for an operator exchangeId={}", exchangeId);
      return null;
    }
    var amount = exchange.payoutAmount(margin);
    if (!amount.isPositive()) {
      var change = exchange.stopPayout(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
      log.error("Nothing to pay out, the Exchange waits for an operator exchangeId={} payout={}", exchangeId, amount);
      return null;
    }
    var changes = stateUpdater.apply(exchange, exchange.payoutSteps(amount, clock));
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    var reference = exchange.referenceOf(Exchange.Stage.PAYOUT_TRIGGERED);
    log.info("Payout requested exchangeId={} reference={} amount={}", exchangeId, reference, amount);
    return new ResultWait(reference, payoutTimeout.duration());
  }

  // Applies venue-service's result for the payout that the Workflow received (#28): a completed payout records its
  // hash, fee and the amount paid out and moves the Exchange to Finished; a failed one is recorded and fails the step,
  // and the Exchange waits for an operator, which the ERROR line reports. A result that changes nothing, such as one
  // applied again, writes nothing. Returns how the payout stands, from what is recorded, so running this again answers
  // the same. Throws ExchangeNotFoundException when no Exchange has the ID, and IllegalStateException when the payout
  // has neither been reported nor waits for its result.
  @Transactional
  public PayoutOutcome applyPayout(UUID exchangeId, PayoutResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.payoutResultSteps(result, clock));
    if (changes.isEmpty()) {
      log.info("Payout result changes nothing exchangeId={} outcome={} stage={}", exchangeId, result.outcome(),
        exchange.getCurrentState());
      return payoutOutcomeOf(exchange);
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (result.outcome() == PayoutOutcome.FAILED) {
      log.error("Payout failed, the Exchange waits for an operator exchangeId={} reference={} reason={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.PAYOUT_TRIGGERED), result.failureReason());
    } else {
      log.info("Payout result applied exchangeId={} transactionHash={} fee={}", exchangeId, result.transactionHash(),
        result.fee());
    }
    return payoutOutcomeOf(saved);
  }

  private static PayoutOutcome payoutOutcomeOf(Exchange exchange) {
    var payout = exchange.payout();
    if (payout == null || payout.state() == TransferState.REQUESTED) {
      throw new IllegalStateException("Exchange %s has no reported payout".formatted(exchange.publicId()));
    }
    return payout.state() == TransferState.COMPLETED ? PayoutOutcome.COMPLETED : PayoutOutcome.FAILED;
  }

  // No payout result came in time (ADR-0024): the step fails and the Exchange waits for an operator, which the ERROR
  // line reports. A result applied in between, or a timeout recorded already, leaves the Exchange as it is. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void payoutTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.PAYOUT_TRIGGERED) {
      log.info("Payout timeout changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    var change = exchange.failPayout(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Payout timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.PAYOUT_TRIGGERED));
  }

  // Requests the Posting of the confirmed payout in the Ledger (#28): the amount paid out, the network fee and the
  // Margin. The Stage change and the request commit together through the outbox. Once requested it changes nothing.
  // Returns what the Workflow waits for: the request's reference and the Posting timeout. Throws
  // ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is retried, when
  // the payout has not completed.
  @Transactional
  public ResultWait requestPayoutPosting(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.PAYOUT_POSTING_TRIGGERED)) {
      log.info("Payout Posting already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestPayoutPosting(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.PAYOUT_POSTING_TRIGGERED), postingTimeout.duration());
  }

  // Applies ledger-service's result for the payout Posting (#28), as applyPosting does for the deposit's: recorded
  // completes the step; refused fails it, which the ERROR line reports for an operator, while the Exchange stays
  // Finished. A result that changes nothing writes nothing. Throws ExchangeNotFoundException when no Exchange has the
  // ID.
  @Transactional
  public void applyPayoutPosting(UUID exchangeId, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.payoutPostingSteps(outcome, clock));
    if (changes.isEmpty()) {
      log.info("Payout Posting result changes nothing exchangeId={} outcome={} stage={}", exchangeId, outcome,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Payout Posting refused, an operator must record it exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.PAYOUT_POSTING_TRIGGERED));
      return;
    }
    log.info("Payout Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

  // No payout Posting result came in time (ADR-0024): the step fails, which the ERROR line reports for an operator,
  // while the Exchange stays Finished. A result applied in between, or a failure recorded already, leaves the Exchange
  // as it is. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void payoutPostingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.PAYOUT_POSTING_TRIGGERED) {
      log.info("Payout Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failPayoutPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Payout Posting timed out, an operator must record it exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.PAYOUT_POSTING_TRIGGERED));
  }

  // What the Workflow waits for once a refund Stage is entered (#30): the refund's result when a refund transfer was
  // requested, none when the Exchange stopped with no transfer.
  public Optional<ResultWait> refundWait(Exchange exchange) {
    if (exchange.refundReason() == null || !exchange.hasBeen(exchange.refundStage())) {
      return Optional.empty();
    }
    return Optional.of(new ResultWait(exchange.referenceOf(exchange.refundStage()), refundTimeout.duration()));
  }

  // Requests the refund of a screened Exchange's deposit to its Refund Address, less the fee estimate for BTC and ETH
  // (#30): the move to Failed with its Status change, the refund transfer and the transfer request commit together
  // through the outbox. A deposit no larger than the fee estimate is not refunded: the Exchange moves to Failed in the
  // Stage that says nothing can be refunded, with no transfer and no Posting. The same holds for an Exchange in Refund
  // Pending once the Guest gave a Refund Address (#31). Once the refund is decided it changes nothing, so the Activity
  // can run again. Returns what the Workflow waits for, or none. Throws ExchangeNotFoundException when no Exchange has
  // the ID, and ExchangeStateMachineException when its screening has not completed.
  @Transactional
  public Optional<ResultWait> requestRefund(UUID exchangeId, RefundReason reason, @Nullable CryptoAmount feeEstimate) {
    var exchange = find(exchangeId);
    if (exchange.isRefundDecided()) {
      log.info("Refund already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return refundWait(exchange);
    }
    if (!exchange.canRefund(feeEstimate)) {
      var change = exchange.stopRefundUnavailable(reason, clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
      log.info("Nothing can be refunded, the deposit is no larger than the network fee exchangeId={} received={} "
        + "fee={}", exchangeId, exchange.amountReceived(), feeEstimate);
      return Optional.empty();
    }
    var changes = stateUpdater.apply(exchange, exchange.refundSteps(reason, feeEstimate, clock));
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    return refundWait(saved);
  }

  // A screened Exchange that must be refunded has no Refund Address (#30): it moves to Refund Pending with no refund
  // transfer and waits for the Guest to give one (#31). Once the refund is decided it changes nothing. An address an
  // operator put on file since the Activity read the Exchange (#42) throws ConcurrentChangeException, which is retried,
  // so the Activity requests the refund to it rather than wait for a signal that never comes. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public Optional<ResultWait> stopWithoutRefundAddress(UUID exchangeId, RefundReason reason) {
    var exchange = find(exchangeId);
    if (exchange.isRefundDecided()) {
      log.info("Refund already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return refundWait(exchange);
    }
    if (exchange.refundAddress() != null) {
      log.info("Refund Address on file since it was read, the refund is tried again exchangeId={}", exchangeId);
      throw ConcurrentChangeException.ofRefundAddressArrived(exchangeId);
    }
    var change = exchange.stopWithoutRefundAddress(reason, clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.info("No Refund Address on file, the Exchange waits for the Guest's Refund Address exchangeId={} reason={}",
      exchangeId, reason);
    return Optional.empty();
  }

  // The fresh Estimate before the sweep drifted beyond the threshold (#32): the Exchange moves to Awaiting Approval
  // with the fresh Estimate and the deadline for the Guest's answer, and the Status change commits with it through the
  // outbox. Once Awaiting Approval was entered it changes nothing. Returns the deadline the Workflow waits until.
  // Throws ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is retried,
  // when the Exchange is not screened clear.
  @Transactional
  public Instant awaitApproval(UUID exchangeId, CryptoAmount freshReceive) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.AWAITING_APPROVAL)) {
      log.info("Awaiting Approval already entered exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return Objects.requireNonNull(exchange.approval()).deadline();
    }
    var change = exchange.awaitApproval(freshReceive, approvalTimeout, clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    var deadline = Objects.requireNonNull(change.exchange().approval()).deadline();
    log.info("Fresh Estimate drifted, the Exchange waits for the Guest's answer exchangeId={} original={} fresh={} "
      + "deadline={}", exchangeId, exchange.receiveAmount(), freshReceive, deadline);
    return deadline;
  }

  // Records the Guest's answer to the new Estimate of an Exchange in Awaiting Approval (#32): the answer and the entry
  // that tells the Workflow commit together through the outbox (ADR-0024). Returns the Exchange saved; a retry with the
  // same Idempotency-Key and answer returns the Exchange as it is and writes nothing. Throws ExchangeNotFoundException
  // when no Exchange has the ID, IdempotencyException when the key came with the other answer,
  // ApprovalNotWantedException when it waits for no answer, and ConcurrentChangeException when another request, or
  // the timeout, changed it at the same moment.
  @Transactional
  public Exchange answerApproval(UUID exchangeId, ApprovalAnswer answer, IdempotencyKey key) {
    var exchange = find(exchangeId);
    if (exchange.approvalAnsweredWith(answer, key)) {
      log.info("Answer already given with this key exchangeId={} answer={}", exchangeId, answer);
      return exchange;
    }
    var change = exchange.answerApproval(answer, key, clock);
    var saved = exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    log.info("Answer to the new Estimate given exchangeId={} answer={}", exchangeId, answer);
    return saved;
  }

  // The deadline for the Guest's answer passed (#32): an answer already on file stands and is returned, so one saved
  // before the timer's Activity ran is followed; with none, the Exchange records that the time ran out, and TIMED_OUT
  // is returned. Run again, it returns the answer recorded and writes nothing. Throws ExchangeNotFoundException when no
  // Exchange has the ID, and IllegalStateException when it never waited for an answer.
  @Transactional
  public ApprovalAnswer closeApproval(UUID exchangeId) {
    var exchange = find(exchangeId);
    var approval = exchange.approval();
    var onFile = approval == null ? null : approval.answer();
    if (onFile != null) {
      log.info("Awaiting Approval closed with the answer on file exchangeId={} answer={}", exchangeId, onFile);
      return onFile;
    }
    var change = exchange.closeApproval(clock);
    exchanges.save(change.exchange());
    log.info("No answer to the new Estimate by the deadline exchangeId={}", exchangeId);
    return ApprovalAnswer.TIMED_OUT;
  }

  // Records the Refund Address the Guest gave an Exchange in Refund Pending (#31): the address and the entry that tells
  // the Workflow commit together through the outbox, so the refund is requested once it commits (ADR-0024). Returns
  // the Exchange saved; a retry with the same Idempotency-Key and address returns the Exchange as it is and writes
  // nothing. Throws ExchangeNotFoundException when no Exchange has the ID, IdempotencyException when the key came with
  // another address, RefundAddressNotWantedException when it waits for no Refund Address, as when one was given
  // already, and ConcurrentChangeException when another request changed it at the same moment.
  @Transactional
  public Exchange giveRefundAddress(UUID exchangeId, String address, IdempotencyKey key) {
    var exchange = find(exchangeId);
    if (exchange.refundAddressGivenWith(address, key)) {
      log.info("Refund Address already given with this key exchangeId={}", exchangeId);
      return exchange;
    }
    var change = exchange.giveRefundAddress(address, key);
    var saved = exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    log.info("Refund Address given exchangeId={}", exchangeId);
    return saved;
  }

  // The Activity that requests the refund failed for good, its cause given (ADR-0024). When a refund Stage was entered
  // after all, by an attempt that committed before a later one failed, nothing changes and the refund's wait, if a
  // transfer was requested, is returned. Otherwise a screened Exchange, one in Refund Pending whose Refund Address was
  // given (#31) before or after its deposit moved to the holding wallet (#34), or one whose new Estimate the Guest
  // declined or did not answer in Awaiting Approval (#32), stops for
  // an operator in the refund's failed Stage, with no refund transfer, which the ERROR line reports, and nothing is
  // returned. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public Optional<ResultWait> refundUnrequested(UUID exchangeId, RefundReason reason, String cause) {
    var exchange = find(exchangeId);
    if (exchange.isRefundDecided()) {
      log.info("Refund already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return refundWait(exchange);
    }
    if (exchange.getCurrentState() != Exchange.Stage.DEPOSIT_SCREENING_COMPLETED
      && exchange.getCurrentState() != Exchange.Stage.REFUND_ADDRESS_MISSING
      && exchange.getCurrentState() != Exchange.Stage.HOLDING_POSTING_COMPLETED
      && exchange.getCurrentState() != Exchange.Stage.HOLDING_POSTING_FAILED
      && !answeredWith(exchange, ApprovalAnswer.DECLINED) && !answeredWith(exchange, ApprovalAnswer.TIMED_OUT)) {
      log.info("Unrequested refund changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return Optional.empty();
    }
    var change = exchange.failRefundRequest(reason, clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Refund could not be requested, the Exchange waits for an operator exchangeId={} cause={}", exchangeId,
      cause);
    return Optional.empty();
  }

  // Whether the Exchange is in Awaiting Approval with this answer on file (#32): one with none can still be answered,
  // so a failed request leaves it alone.
  private static boolean answeredWith(Exchange exchange, ApprovalAnswer answer) {
    var approval = exchange.approval();
    return exchange.getCurrentState() == Exchange.Stage.AWAITING_APPROVAL && approval != null
      && approval.answer() == answer;
  }

  // Applies custody-service's result for the refund that the Workflow received (#30), as applySweep does for the
  // sweep's: a completed refund records its hash and fee and moves the Exchange to Refunded; a failed one is recorded
  // and fails the step, and the Exchange waits for an operator, which the ERROR line reports. A result that changes
  // nothing writes nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applyRefund(UUID exchangeId, TransferResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.refundResultSteps(result, clock));
    if (changes.isEmpty()) {
      log.info("Refund result changes nothing exchangeId={} outcome={} stage={}", exchangeId, result.outcome(),
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (result.outcome() == TransferOutcome.FAILED) {
      log.error("Refund failed, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(exchange.refundStage()));
      return;
    }
    log.info("Refund result applied exchangeId={} outcome={} transactionHash={}", exchangeId, result.outcome(),
      result.transactionHash());
  }

  // No refund result came in time (ADR-0024): the step fails and the Exchange waits for an operator, which the ERROR
  // line reports. A result applied in between, or a timeout recorded already, leaves the Exchange as it is. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void refundTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.refundReason() == null || exchange.getCurrentState() != exchange.refundStage()) {
      log.info("Refund timeout changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    var change = exchange.failRefund(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Refund timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(exchange.refundStage()));
  }

  // Asks ledger-service to record the confirmed refund and its network fee (#30): the Stage change and the Posting
  // request commit together through the outbox. Once requested it changes nothing. Returns what the Workflow waits
  // for. Throws ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is
  // retried, when its refund has not completed.
  @Transactional
  public ResultWait requestRefundPosting(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.REFUND_POSTING_TRIGGERED)) {
      log.info("Refund Posting already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestRefundPosting(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.REFUND_POSTING_TRIGGERED), postingTimeout.duration());
  }

  // Applies ledger-service's result for the refund Posting (#30), as applyPayoutPosting does: recorded completes the
  // step; refused fails it, which the ERROR line reports for an operator, while the Exchange stays Refunded. A result
  // that changes nothing writes nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applyRefundPosting(UUID exchangeId, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.refundPostingSteps(outcome, clock));
    if (changes.isEmpty()) {
      log.info("Refund Posting result changes nothing exchangeId={} outcome={} stage={}", exchangeId, outcome,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Refund Posting refused, an operator must record it exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.REFUND_POSTING_TRIGGERED));
      return;
    }
    log.info("Refund Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

  // No refund Posting result came in time (ADR-0024): the step fails, which the ERROR line reports for an operator,
  // while the Exchange stays Refunded. A result applied in between, or a failure recorded already, leaves the Exchange
  // as it is. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void refundPostingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.REFUND_POSTING_TRIGGERED) {
      log.info("Refund Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failRefundPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Refund Posting timed out, an operator must record it exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.REFUND_POSTING_TRIGGERED));
  }

  // When the deposit of an Exchange in Refund Pending with no Refund Address is due to move to the holding wallet
  // (#34): the configured delay after it entered Refund Pending, whether or not a Refund Address has arrived since, so
  // the Workflow still waits for its signal. None in any other Stage. Throws ExchangeNotFoundException when no
  // Exchange has the ID.
  @Transactional(readOnly = true)
  public Optional<Instant> holdingMoveDueAt(UUID exchangeId) {
    return Optional.ofNullable(find(exchangeId).holdingMoveDueAt(holdingMoveDelay));
  }

  // What was decided when the Workflow's holding-move timer fired, read back once the Exchange left Refund Pending, so
  // the Activity can run again: the move's wait once it was requested; a Refund Address on file, refunded instead;
  // nothing to move once the deposit was too small; or the move stopped for an operator (#34).
  public HoldingMoveStart holdingMoveStart(Exchange exchange) {
    if (exchange.holdingMove() != null) {
      return HoldingMoveStart.requested(holdingMoveWait(exchange));
    }
    if (exchange.getCurrentState() == Exchange.Stage.HOLDING_MOVE_FAILED) {
      return HoldingMoveStart.stopped();
    }
    if (exchange.getCurrentState() == Exchange.Stage.REFUND_UNAVAILABLE && exchange.refundAddress() == null) {
      return HoldingMoveStart.nothingToMove();
    }
    return HoldingMoveStart.addressOnFile();
  }

  // Moves the deposit of an Exchange in Refund Pending with no Refund Address to the holding wallet (#34, ADR-0004):
  // the move Stage, the move transfer and custody-service's transfer request commit together through the outbox, with
  // no Status change. A Refund Address on file, which may have arrived since the fee was read, is refunded instead.
  // A deposit no larger than twice the fee estimate (the move's and the later refund's) is not moved: the Exchange
  // moves to Failed with nothing to refund. Once the Exchange left Refund Pending it changes nothing and answers what
  // was decided. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public HoldingMoveStart requestHoldingMove(UUID exchangeId, @Nullable CryptoAmount feeEstimate) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.REFUND_ADDRESS_MISSING) {
      log.info("Move to the holding wallet already decided exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return holdingMoveStart(exchange);
    }
    if (exchange.refundAddress() != null) {
      log.info("Refund Address on file when the move was due, the refund is requested instead exchangeId={}",
        exchangeId);
      return HoldingMoveStart.addressOnFile();
    }
    if (!exchange.canMoveToHolding(feeEstimate)) {
      var change = exchange.stopRefundUnavailable(Objects.requireNonNull(exchange.refundReason()), clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
      log.info("Nothing can be moved or refunded, the deposit is no larger than the network fees exchangeId={} "
        + "received={} fee={}", exchangeId, exchange.amountReceived(), feeEstimate);
      return HoldingMoveStart.nothingToMove();
    }
    var change = exchange.requestHoldingMove(feeEstimate, clock);
    var saved = exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    return HoldingMoveStart.requested(holdingMoveWait(saved));
  }

  // The Activity that requests the move failed for good, its cause given (ADR-0024). Once the Exchange left Refund
  // Pending, as when an earlier attempt requested the move after all, nothing changes and what was decided is answered.
  // A Refund Address on file is refunded instead. Otherwise the Exchange stops for an operator in the move's failed
  // Stage with no move transfer, which the ERROR line reports. Throws ExchangeNotFoundException when no Exchange has
  // the ID.
  @Transactional
  public HoldingMoveStart holdingMoveUnrequested(UUID exchangeId, String cause) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.REFUND_ADDRESS_MISSING) {
      log.info("Unrequested move changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return holdingMoveStart(exchange);
    }
    if (exchange.refundAddress() != null) {
      return HoldingMoveStart.addressOnFile();
    }
    var change = exchange.failHoldingMoveRequest(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Move to the holding wallet could not be requested, the Exchange waits for an operator exchangeId={} "
      + "cause={}", exchangeId, cause);
    return HoldingMoveStart.stopped();
  }

  // Applies custody-service's result for the move that the Workflow received (#34), as applyRefund does for the
  // refund's: a completed move records its hash and fee; a failed one is recorded and fails the step, and the Exchange
  // waits for an operator, which the ERROR line reports. Returns whether the move completed. A result that changes
  // nothing writes nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public boolean applyHoldingMove(UUID exchangeId, TransferResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.holdingMoveResultSteps(result, clock));
    if (changes.isEmpty()) {
      log.info("Move result changes nothing exchangeId={} outcome={} stage={}", exchangeId, result.outcome(),
        exchange.getCurrentState());
      return exchange.hasBeen(Exchange.Stage.HOLDING_MOVE_COMPLETED);
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (result.outcome() == TransferOutcome.FAILED) {
      log.error("Move to the holding wallet failed, the Exchange waits for an operator exchangeId={} reference={}",
        exchangeId, exchange.referenceOf(Exchange.Stage.HOLDING_MOVE_TRIGGERED));
      return false;
    }
    log.info("Move result applied exchangeId={} outcome={} transactionHash={}", exchangeId, result.outcome(),
      result.transactionHash());
    return true;
  }

  // No result for the move came in time (ADR-0024): the step fails and the Exchange waits for an operator, which the
  // ERROR line reports. A result applied in between, or a timeout recorded already, leaves the Exchange as it is.
  // Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void holdingMoveTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.HOLDING_MOVE_TRIGGERED) {
      log.info("Move timeout changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    var change = exchange.failHoldingMove(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Move to the holding wallet timed out, the Exchange waits for an operator exchangeId={} reference={}",
      exchangeId, exchange.referenceOf(Exchange.Stage.HOLDING_MOVE_TRIGGERED));
  }

  // Asks ledger-service to record the confirmed move (#34): the Stage change and the Posting request commit together
  // through the outbox. Once requested it changes nothing. Returns what the Workflow waits for. Throws
  // ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is retried, when
  // its move has not completed.
  @Transactional
  public ResultWait requestHoldingPosting(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.HOLDING_POSTING_TRIGGERED)) {
      log.info("Holding Posting already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestHoldingPosting(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.HOLDING_POSTING_TRIGGERED), postingTimeout.duration());
  }

  // Applies ledger-service's result for the move's Posting (#34): recorded completes the step; refused fails it,
  // which the ERROR line reports for an operator, while the Exchange goes on waiting for the Guest's claim. A result
  // that changes nothing writes nothing. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void applyHoldingPosting(UUID exchangeId, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.holdingPostingSteps(outcome, clock));
    if (changes.isEmpty()) {
      log.info("Holding Posting result changes nothing exchangeId={} outcome={} stage={}", exchangeId, outcome,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Holding Posting refused, an operator must record it exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.HOLDING_POSTING_TRIGGERED));
      return;
    }
    log.info("Holding Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

  // No result for the move's Posting came in time (ADR-0024): the step fails, which the ERROR line reports for an
  // operator, while the Exchange goes on waiting for the Guest's claim. A result applied in between, or a failure
  // recorded already, leaves the Exchange as it is. Throws ExchangeNotFoundException when no Exchange has the ID.
  @Transactional
  public void holdingPostingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.HOLDING_POSTING_TRIGGERED) {
      log.info("Holding Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failHoldingPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Holding Posting timed out, an operator must record it exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.HOLDING_POSTING_TRIGGERED));
  }

  private ResultWait holdingMoveWait(Exchange exchange) {
    return new ResultWait(exchange.referenceOf(Exchange.Stage.HOLDING_MOVE_TRIGGERED), refundTimeout.duration());
  }

  // The Exchange is finished with its Deposit Address (#33): its payout's or its refund's Posting result is applied, or
  // its late-deposit window ended with no deposit. The cooldown starts, ending the configured cooldown from the clock's
  // time, and is saved with no Stage change and nothing published. Once started it changes nothing. Returns when the
  // cooldown ends. Throws ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException,
  // which is retried, when the Exchange is not finished with its address.
  @Transactional
  public Instant startCooldown(UUID exchangeId) {
    var exchange = find(exchangeId);
    var recorded = exchange.depositAddressCooldown();
    if (recorded != null) {
      log.info("Deposit Address cooldown already started exchangeId={} endsAt={}", exchangeId, recorded.endsAt());
      return recorded.endsAt();
    }
    var change = exchange.startCooldown(addressCooldown, lateDepositWindow, clock);
    exchanges.save(change.exchange());
    var endsAt = Objects.requireNonNull(change.exchange().depositAddressCooldown()).endsAt();
    log.info("Deposit Address cooldown started exchangeId={} stage={} endsAt={}", exchangeId,
      exchange.getCurrentState(), endsAt);
    return endsAt;
  }

  // The cooldown ended with no other transfer on the address (#33): the release is recorded on the Exchange and
  // custody-service's release request commits with it through the outbox, keyed by the Exchange ID; it asks for no
  // result (ADR-0029). Once released it changes nothing and publishes nothing, so each address is released once. Throws
  // ExchangeNotFoundException when no Exchange has the ID, and ExchangeStateMachineException, which is retried, before
  // the cooldown ends, or when another transfer keeps the address.
  @Transactional
  public void releaseAddress(UUID exchangeId) {
    var exchange = find(exchangeId);
    var recorded = exchange.depositAddressCooldown();
    if (recorded != null && recorded.isReleased()) {
      log.info("Deposit Address release already requested exchangeId={} releasedAt={}", exchangeId,
        recorded.releasedAt());
      return;
    }
    var change = exchange.releaseAddress(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    log.info("Deposit Address release requested exchangeId={}", exchangeId);
  }

  // A transfer other than the Exchange's deposit was reported on its Deposit Address after the deposit was confirmed,
  // or after its late-deposit window ended (#33): the transfer keeps the address, recorded on the cooldown with nothing
  // published, so no release is requested, and an ERROR line tells an operator to return the deposit (#140 refunds
  // it). Once a transfer keeps the address it changes nothing. Throws ExchangeNotFoundException when no Exchange has
  // the ID, and ExchangeStateMachineException, which is retried, with no cooldown or once the address was released.
  @Transactional
  public void holdAddress(UUID exchangeId, String transferId) {
    var exchange = find(exchangeId);
    var recorded = exchange.depositAddressCooldown();
    if (recorded != null && recorded.isHeld()) {
      log.info("Deposit Address already kept exchangeId={} transferId={} keptBy={}", exchangeId, transferId,
        recorded.heldBy());
      return;
    }
    var change = exchange.holdAddress(transferId, clock);
    exchanges.save(change.exchange());
    log.error("Another transfer was sent to the Deposit Address, which is kept; an operator must return the deposit "
      + "exchangeId={} transferId={}", exchangeId, transferId);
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
