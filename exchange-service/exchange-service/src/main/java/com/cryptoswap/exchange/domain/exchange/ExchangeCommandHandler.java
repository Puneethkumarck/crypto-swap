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
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositMinimums;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveDelay;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.LateDepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningStart;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningState;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderCap;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderState;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueReturnTransfer;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffDue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExchangeCommandHandler {

  private static final Set<Exchange.Stage> SCREENING_STAGES = Set.of(Exchange.Stage.REFUND_SCREENING_TRIGGERED,
    Exchange.Stage.REFUND_SCREENING_COMPLETED, Exchange.Stage.REFUND_SCREENING_FAILED);

  private final ExchangeRepository exchanges;
  private final EventPublisher<StateChangedEvent> eventPublisher;
  private final DepositWindow depositWindow;
  private final LateDepositWindow lateDepositWindow;
  private final RequiredConfirmations requiredConfirmations;
  private final ExtraDepositMinimums extraDepositMinimums;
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

  @Transactional
  public Exchange create(NewExchange created) {
    var change = Exchange.createNew(created, depositWindow, clock);
    var saved = exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    return saved;
  }

  @Transactional
  public DepositProgress recordDeposit(UUID exchangeId, SeenDeposit seen) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.depositSteps(seen, requiredConfirmations,
      extraDepositMinimums, clock));
    if (changes.isEmpty()) {
      logUnchanged(exchange, seen);
      return exchange.depositProgress();
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    logLateConfirmation(exchange, saved, seen.transferId());
    log.info("Deposit recorded exchangeId={} transferId={} confirmations={} stage={}", exchangeId,
      seen.transferId(), seen.confirmations(), saved.getCurrentState());
    return saved.depositProgress();
  }

  private static void logLateConfirmation(Exchange before, Exchange after, String transferId) {
    var closed = before.extraDepositOf(transferId)
      .filter(record -> record.getCurrentState() == ExtraDeposit.Status.CLOSED);
    var reopened = after.extraDepositOf(transferId)
      .filter(record -> record.getCurrentState() == ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED);
    if (closed.isPresent() && reopened.isPresent()) {
      log.error("Extra deposit confirmed after an operator closed it while confirming; its deposit Posting is "
        + "requested and an operator must reconcile it exchangeId={} transferId={} reference={}", after.publicId(),
        transferId, reopened.get().awaitedReference().orElse(null));
    }
  }

  @Transactional
  public LaterDeposit recordLaterDeposit(UUID exchangeId, SeenDeposit seen) {
    recordDeposit(exchangeId, seen);
    return new LaterDeposit(false);
  }

  @Transactional
  public void dropExtraDeposit(UUID exchangeId, String transferId) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.dropExtraDepositSteps(transferId, clock));
    if (changes.isEmpty()) {
      log.info("Extra deposit drop changes nothing exchangeId={} transferId={}", exchangeId, transferId);
      return;
    }
    var saved = save(exchange, changes);
    var record = saved.requireExtraDeposit(transferId);
    var loss = record.dropLoss();
    if (loss.isPresent()) {
      eventPublisher.publish(new WriteOffDue(exchangeId, loss.get()));
      log.error("Extra deposit dropped after its return was sent; a write-off of its loss is recorded for an "
        + "operator's approval exchangeId={} transferId={} status={} origin={}", exchangeId, transferId,
        record.getCurrentState(), loss.get().origin());
      return;
    }
    if (record.returnWasSent()) {
      log.error("Extra deposit dropped while its return is in flight; a completed return is written off, a failed "
        + "one reversed exchangeId={} transferId={} status={}", exchangeId, transferId, record.getCurrentState());
      return;
    }
    if (record.wasClosed() && record.getCurrentState() == ExtraDeposit.Status.DROP_POSTING_TRIGGERED) {
      log.error("Extra deposit dropped after an operator closed it; its deposit Posting is reversed, review it "
        + "exchangeId={} transferId={} status={}", exchangeId, transferId, record.getCurrentState());
      return;
    }
    if (record.closedWhileConfirming() && record.getCurrentState() == ExtraDeposit.Status.DROPPED) {
      log.warn("Extra deposit dropped after an operator closed it while confirming; nothing was posted "
        + "exchangeId={} transferId={}", exchangeId, transferId);
      return;
    }
    if (record.wasClosed() && record.getCurrentState() == ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED) {
      log.error("Extra deposit dropped after a late confirmation reopened it; nothing is reversed, an operator "
        + "must reconcile it exchangeId={} transferId={} status={}", exchangeId, transferId,
        record.getCurrentState());
      return;
    }
    if (record.wasClosed()) {
      log.warn("Extra deposit dropped after a late confirmation reopened it; its deposit Posting's result decides "
        + "what an operator must reconcile exchangeId={} transferId={} status={}", exchangeId, transferId,
        record.getCurrentState());
      return;
    }
    log.warn("Extra deposit dropped exchangeId={} transferId={} status={}", exchangeId, transferId,
      record.getCurrentState());
  }

  @Transactional
  public ExtraDepositStep nextExtraDepositStep(UUID exchangeId, String transferId) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.extraDepositDueSteps(transferId, addressCooldown, clock));
    var current = changes.isEmpty() ? exchange : save(exchange, changes);
    logCooldownDepositStop(exchange, current, transferId);
    var step = current.extraDepositStep(transferId, postingTimeout, refundTimeout, screeningTimeout,
      holdingMoveDelay);
    log.info("Extra deposit step exchangeId={} transferId={} status={} settled={} awaits={}", exchangeId,
      transferId, current.requireExtraDeposit(transferId).getCurrentState(), step.settled(),
      step.awaited() == null ? null : step.awaited().reference());
    return step;
  }

  @Transactional
  public void moveExtraDepositToHolding(UUID exchangeId, String transferId, RefundFeeQuote fee) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.extraDepositHoldingMoveSteps(transferId, fee,
      addressCooldown, clock));
    if (changes.isEmpty()) {
      log.info("Cooldown deposit's holding move changes nothing exchangeId={} transferId={}", exchangeId,
        transferId);
      return;
    }
    var saved = save(exchange, changes);
    logCooldownDepositStop(exchange, saved, transferId);
  }

  @Transactional
  public void applyExtraDepositPosting(UUID exchangeId, String transferId, String reference, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.extraDepositPostedSteps(transferId, reference, outcome,
      addressCooldown, clock));
    if (changes.isEmpty()) {
      log.info("Extra deposit Posting result changes nothing exchangeId={} transferId={} reference={}", exchangeId,
        transferId, reference);
      return;
    }
    var saved = save(exchange, changes);
    var record = saved.requireExtraDeposit(transferId);
    if (outcome == PostingOutcome.REFUSED && record.getCurrentState() == ExtraDeposit.Status.DROPPED) {
      log.warn("ledger-service refused the deposit Posting of a dropped extra deposit; nothing was posted "
        + "exchangeId={} transferId={} reference={}", exchangeId, transferId, reference);
      return;
    }
    if (outcome == PostingOutcome.REFUSED) {
      log.error("ledger-service refused the extra deposit's Posting; an operator must retry it exchangeId={} "
        + "transferId={} reference={}", exchangeId, transferId, reference);
      return;
    }
    if (record.wasClosed() && record.isReportedDropped()
      && record.getCurrentState() == ExtraDeposit.Status.DEPOSIT_POSTING_COMPLETED) {
      log.error("Deposit Posting recorded for a reopened extra deposit whose transfer dropped; nothing is reversed, "
        + "an operator must reconcile it exchangeId={} transferId={} reference={}", exchangeId, transferId,
        reference);
      return;
    }
    log.info("Extra deposit Posting applied exchangeId={} transferId={} status={}", exchangeId, transferId,
      saved.requireExtraDeposit(transferId).getCurrentState());
  }

  @Transactional
  public void applyExtraDepositScreening(UUID exchangeId, String transferId, String reference,
    ScreeningDecision decision, RefundFeeQuote fee) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.extraDepositScreenedSteps(transferId, reference, decision,
      fee, addressCooldown, clock));
    if (changes.isEmpty()) {
      log.info("Extra deposit screening decision changes nothing exchangeId={} transferId={} reference={}",
        exchangeId, transferId, reference);
      return;
    }
    var saved = save(exchange, changes);
    var was = exchange.requireExtraDeposit(transferId).getCurrentState();
    if (was == ExtraDeposit.Status.REFUND_SCREENING_TRIGGERED) {
      logRefundScreened(exchange, saved, transferId, reference, decision);
      return;
    }
    if (decision != ScreeningDecision.PROCEED) {
      log.error("Screening holds or refuses the cooldown deposit, which keeps the Deposit Address; an operator must "
        + "review it exchangeId={} transferId={} reference={} decision={}", exchangeId, transferId, reference,
        decision);
      return;
    }
    log.info("Extra deposit screened exchangeId={} transferId={} decision={}", exchangeId, transferId, decision);
  }

  private static void logRefundScreened(Exchange before, Exchange after, String transferId, String reference,
    ScreeningDecision decision) {
    var exchangeId = after.publicId();
    var now = after.requireExtraDeposit(transferId).getCurrentState();
    if (now == ExtraDeposit.Status.REFUND_SCREENING_FAILED) {
      log.error("Screening holds or refuses the Refund Address, so the cooldown deposit's refund is not sent; an "
        + "operator must retry it or set another Refund Address exchangeId={} transferId={} reference={} decision={}",
        exchangeId, transferId, reference, decision);
      return;
    }
    logCooldownDepositStop(before, after, transferId);
    log.info("Cooldown deposit's Refund Address screened, its refund goes on exchangeId={} transferId={} "
      + "reference={} status={}", exchangeId, transferId, reference, now);
  }

  private static void logCooldownDepositStop(Exchange before, Exchange after, String transferId) {
    var was = before.requireExtraDeposit(transferId).getCurrentState();
    var now = after.requireExtraDeposit(transferId).getCurrentState();
    if (was == now) {
      return;
    }
    var exchangeId = after.publicId();
    var deposit = after.requireExtraDeposit(transferId);
    switch (now) {
      case REFUND_ADDRESS_MISSING -> log.info("The cooldown deposit waits in Refund Pending for a Refund Address "
        + "exchangeId={} transferId={}", exchangeId, transferId);
      case REFUND_SCREENING_TRIGGERED -> log.info("The Refund Address is screened before the cooldown deposit's "
        + "refund exchangeId={} transferId={} reference={}", exchangeId, transferId,
        deposit.awaitedReference().orElse(null));
      case HOLDING_MOVE_TRIGGERED -> log.info("The cooldown deposit is moved to the holding wallet exchangeId={} "
        + "transferId={}", exchangeId, transferId);
      case HOLDING_MOVE_FAILED -> log.error("The cooldown deposit's move to the holding wallet failed; it keeps the "
        + "Deposit Address and an operator must retry or close it exchangeId={} transferId={} reference={}",
        exchangeId, transferId, deposit.holdingMove() == null
          ? null
          : deposit.referenceOf(ExtraDeposit.Step.HOLD, deposit.holdingMove().attempt()));
      case HOLDING_REFUND_FAILED -> log.error("The cooldown deposit's refund from the holding wallet failed; an "
        + "operator must retry it exchangeId={} transferId={}", exchangeId, transferId);
      case NOTHING_TO_REFUND -> log.info("The cooldown deposit is too small to move or refund after network fees "
        + "exchangeId={} transferId={}", exchangeId, transferId);
      case REFUND_UNAVAILABLE -> log.error("The cooldown deposit cannot be refunded: no network-fee estimate below "
        + "its amount; it keeps the Deposit Address and an operator must return it exchangeId={} transferId={}",
        exchangeId, transferId);
      default -> {
      }
    }
  }

  @Transactional
  public void releaseAddressAfterCooldown(UUID exchangeId, String transferId, Instant releaseAt) {
    var exchange = find(exchangeId);
    var change = exchange.releaseAddressAfterCooldown(releaseAt, clock);
    if (change.exchange().equals(exchange)) {
      log.info("Deposit Address release after the cooldown deposit changes nothing exchangeId={} transferId={} "
        + "releaseAt={}", exchangeId, transferId, releaseAt);
      return;
    }
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    var cooldown = Objects.requireNonNull(change.exchange().depositAddressCooldown());
    if (change.event() == null) {
      log.warn("Deposit Address kept for an extra deposit after the restarted cooldown exchangeId={} keptBy={}",
        exchangeId, cooldown.heldBy());
      return;
    }
    log.info("Deposit Address release requested after the restarted cooldown exchangeId={} transferId={}",
      exchangeId, transferId);
  }

  @Transactional
  public void applyExtraDepositTransfer(UUID exchangeId, String transferId, String reference,
    TransferResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.extraDepositTransferSteps(transferId, reference, result,
      clock));
    if (changes.isEmpty()) {
      log.info("Extra deposit return result changes nothing exchangeId={} transferId={} reference={}", exchangeId,
        transferId, reference);
      return;
    }
    var saved = save(exchange, changes);
    if (result.outcome() == TransferOutcome.FAILED) {
      logCooldownDepositStop(exchange, saved, transferId);
      if (saved.requireExtraDeposit(transferId).getCurrentState() == ExtraDeposit.Status.RETURN_FAILED) {
        log.error("The extra deposit's return failed; an operator must order another or close it exchangeId={} "
          + "transferId={} reference={}", exchangeId, transferId, reference);
      }
      return;
    }
    log.info("Extra deposit returned exchangeId={} transferId={} reference={} hash={}", exchangeId, transferId,
      reference, result.transactionHash());
    saved.requireExtraDeposit(transferId).dropLoss().ifPresent(loss -> {
      eventPublisher.publish(new WriteOffDue(exchangeId, loss));
      log.error("Extra deposit returned after its transfer was dropped; a write-off of its loss is recorded for an "
        + "operator's approval exchangeId={} transferId={} origin={}", exchangeId, transferId, loss.origin());
    });
  }

  @Transactional
  public void extraDepositTimedOut(UUID exchangeId, String transferId, String reference) {
    var exchange = find(exchangeId);
    var change = exchange.extraDepositTimedOut(transferId, reference);
    log.error("No result for the extra deposit's step in time; an operator must look at it exchangeId={} "
      + "transferId={} reference={}", exchangeId, transferId, reference);
    if (change.exchange().equals(exchange)) {
      return;
    }
    exchanges.save(change.exchange());
  }

  private Exchange save(Exchange before, List<ExchangeChangeResult> changes) {
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(before, changes);
    return saved;
  }

  @Transactional
  public DepositProgress dropDeposit(UUID exchangeId, String transferId) {
    var exchange = find(exchangeId);
    if (exchange.extraDepositOf(transferId).isPresent()) {
      dropExtraDeposit(exchangeId, transferId);
      return exchange.depositProgress();
    }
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
    if (fit == DropFit.NOT_RECORDED) {
      log.info("Transfer seen while the deposit confirmed dropped exchangeId={} transferId={}", exchangeId,
        transferId);
      return saved.depositProgress();
    }
    log.warn("Deposit dropped, the Exchange waits for a deposit again exchangeId={} transferId={}", exchangeId,
      transferId);
    return saved.depositProgress();
  }

  private static void logDroppedAfterConfirmation(Exchange exchange, String transferId) {
    log.error("Deposit dropped after its confirmations, nothing changed, the Exchange waits for an operator "
      + "exchangeId={} transferId={} stage={}", exchange.publicId(), transferId, exchange.getCurrentState());
  }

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
    return new ResultWait(exchange.depositPostingReference(), postingTimeout.duration());
  }

  @Transactional
  public void applyPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.postingSteps(reference, outcome, clock));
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
        reference);
      return;
    }
    log.info("Deposit Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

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
      exchange.depositPostingReference());
  }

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

  public ResultWait sweepWait(Exchange exchange) {
    return new ResultWait(exchange.sweepReference(), sweepTimeout.duration());
  }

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

  @Transactional
  public Optional<ResultWait> sweepUnrequested(UUID exchangeId, String cause) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.SWEEP_TRIGGERED)) {
      log.info("Sweep already requested, its result is awaited exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return Optional.of(sweepWait(exchange));
    }
    if (exchange.getCurrentState() == Exchange.Stage.SWEEP_FAILED) {
      endFailedRestart(exchange);
      log.error("Sweep could not be requested again, the Exchange waits for an operator exchangeId={} cause={}",
        exchangeId, cause);
      return Optional.empty();
    }
    if (!sweepWasDue(exchange)) {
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

  private static boolean sweepWasDue(Exchange exchange) {
    return screenedOrReleased(exchange) || awaitsApprovalAnsweredWith(exchange, ApprovalAnswer.APPROVED);
  }

  private static boolean screenedOrReleased(Exchange exchange) {
    return exchange.getCurrentState() == Exchange.Stage.DEPOSIT_SCREENING_COMPLETED
      || exchange.getCurrentState() == Exchange.Stage.DEPOSIT_RELEASED;
  }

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
        exchange.sweepReference());
      return;
    }
    log.info("Sweep result applied exchangeId={} outcome={} transactionHash={}", exchangeId, result.outcome(),
      result.transactionHash());
  }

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
      exchange.sweepReference());
  }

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
    return new ResultWait(exchange.sweepPostingReference(), postingTimeout.duration());
  }

  @Transactional
  public void applySweepPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.sweepPostingSteps(reference, outcome, clock));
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
        reference);
      return;
    }
    log.info("Sweep Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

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
      exchange.sweepPostingReference());
  }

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
    return new ResultWait(exchange.venueOrderPostingReference(number), postingTimeout.duration());
  }

  @Transactional
  public void applyVenueOrderPosting(UUID exchangeId, int number, String reference, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.venueOrderPostingSteps(number, reference, outcome, clock));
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
        exchangeId, reference);
      return;
    }
    log.info("Venue Order Posting result applied exchangeId={} number={} outcome={}", exchangeId, number, outcome);
  }

  @Transactional
  public void venueOrderPostingTimedOut(UUID exchangeId, int number) {
    var exchange = find(exchangeId);
    if (!awaitsVenueOrderPostingResult(exchange, number)) {
      log.info("Venue Order Posting timeout changes nothing exchangeId={} number={} stage={}", exchangeId, number,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failVenueOrderPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Venue Order Posting timed out, the Exchange waits for an operator exchangeId={} reference={}",
      exchangeId, exchange.venueOrderPostingReference(number));
  }

  private static boolean awaitsVenueOrderPostingResult(Exchange exchange, int number) {
    var last = exchange.lastVenueOrder();
    return last != null && last.number() == number
      && exchange.getCurrentState() == Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED;
  }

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
        Objects.requireNonNull(exchange.payout()).reference(), result.failureReason());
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
      Objects.requireNonNull(exchange.payout()).reference());
  }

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

  @Transactional(readOnly = true)
  public Optional<Exchange.Stage> stopOf(UUID exchangeId) {
    return find(exchangeId).retryStop();
  }

  @Transactional
  public Recovery carryOutRecovery(UUID exchangeId, Exchange.Stage stop) {
    var exchange = find(exchangeId);
    var open = exchange.openRecovery();
    if (open == null) {
      return recoveryCarriedOut(exchange, stop);
    }
    if (open.action() == RecoveryAction.RETURN) {
      log.info("Return from the Venue ordered exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return returnOf(exchange, stop);
    }
    if (open.action() == RecoveryAction.REFUND) {
      log.info("Refund from custody ordered exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return Recovery.refunding();
    }
    var restarts = exchange.restartsOnRetry();
    var changes = stateUpdater.apply(exchange, exchange.retrySteps(margin, clock));
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (restarts) {
      log.info("Step restarted from its start exchangeId={} stage={}", exchangeId, saved.getCurrentState());
      return Recovery.restarted();
    }
    if (saved.getCurrentState() == exchange.getCurrentState()) {
      log.error("Retry changes nothing, the Exchange waits for an operator exchangeId={} stage={}", exchangeId,
        saved.getCurrentState());
      return Recovery.none();
    }
    var recovery = retried(saved, stop);
    log.info("Step retried exchangeId={} stage={} reference={}", exchangeId, saved.getCurrentState(),
      Objects.requireNonNull(recovery.resultWait()).reference());
    return recovery;
  }

  private Recovery recoveryCarriedOut(Exchange exchange, Exchange.Stage stop) {
    var last = exchange.recoveries().isEmpty() ? null : exchange.recoveries().getLast();
    if (last != null && last.isCarriedOut() && last.stage() == stop && exchange.getCurrentState() == stop
      && exchange.restartsOnRetry() && last.action() == RecoveryAction.RETRY
      && !last.orderedAt().isBefore(exchange.stageHistory().getLast().changedAt().toInstant())) {
      log.info("Recovery order already carried out exchangeId={} action={} stage={}", exchange.publicId(),
        last.action(), exchange.getCurrentState());
      return Recovery.restarted();
    }
    if (last == null || !last.isCarriedOut() || last.stage() != stop || exchange.getCurrentState() == stop) {
      log.info("No recovery order to carry out exchangeId={} stage={}", exchange.publicId(),
        exchange.getCurrentState());
      return Recovery.none();
    }
    log.info("Recovery order already carried out exchangeId={} action={} stage={}", exchange.publicId(),
      last.action(), exchange.getCurrentState());
    return switch (last.action()) {
      case RETURN -> returnOf(exchange, stop);
      case REFUND -> Recovery.refunding();
      case RETRY -> restartedOnRetry(exchange, stop) ? Recovery.restarted() : retried(exchange, stop);
    };
  }

  private static Recovery returnOf(Exchange exchange, Exchange.Stage stop) {
    return stop == Exchange.Stage.VENUE_ORDER_FAILED && exchange.partConverted()
      ? Recovery.sellingBack()
      : Recovery.returning();
  }

  private static boolean restartedOnRetry(Exchange exchange, Exchange.Stage stop) {
    return (stop == Exchange.Stage.HOLDING_MOVE_FAILED && exchange.holdingMove() == null)
      || (stop == Exchange.Stage.REFUND_FAILED && exchange.screensRefundRetry())
      || (stop == Exchange.Stage.VENUE_RETURN_FAILED && exchange.screensVenueReturnRetry());
  }

  private Recovery retried(Exchange exchange, Exchange.Stage stop) {
    return switch (stop) {
      case DEPOSIT_POSTING_FAILED -> Recovery.retried(new ResultWait(exchange.depositPostingReference(),
        postingTimeout.duration()), 0);
      case DEPOSIT_SCREENING_FAILED -> Recovery.retried(new ResultWait(
        exchange.referenceOf(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED), screeningTimeout.duration()), 0);
      case SWEEP_FAILED -> Recovery.retried(sweepWait(exchange), 0);
      case HOLDING_MOVE_FAILED -> Recovery.retried(holdingMoveWait(exchange), 0);
      case REFUND_FAILED -> Recovery.retried(new ResultWait(exchange.refundReference(), refundTimeout.duration()), 0);
      case REFUND_SCREENING_FAILED -> Recovery.retried(refundScreeningWait(exchange), 0);
      case REFUND_POSTING_FAILED -> Recovery.retried(new ResultWait(exchange.refundPostingReference(),
        postingTimeout.duration()), 0);
      case VENUE_CREDIT_FAILED -> Recovery.retried(new ResultWait(
        exchange.referenceOf(Exchange.Stage.VENUE_CREDIT_TRIGGERED), venueCreditTimeout.duration()), 0);
      case SWEEP_POSTING_FAILED -> Recovery.retried(new ResultWait(exchange.sweepPostingReference(),
        postingTimeout.duration()), 0);
      case VENUE_ORDER_FAILED -> {
        var order = Objects.requireNonNull(exchange.lastVenueOrder(), "a retried Venue Order");
        yield Recovery.retried(new ResultWait(order.reference(), venueOrderTimeout.duration()), order.number());
      }
      case VENUE_ORDER_POSTING_FAILED -> {
        var number = Objects.requireNonNull(exchange.lastVenueOrder(), "a retried Venue Order").number();
        yield Recovery.retried(new ResultWait(exchange.venueOrderPostingReference(number), postingTimeout.duration()),
          number);
      }
      case PAYOUT_FAILED -> Recovery.retried(new ResultWait(
        Objects.requireNonNull(exchange.payout(), "a retried payout").reference(), payoutTimeout.duration()), 0);
      case VENUE_RETURN_FAILED -> Recovery.retried(new ResultWait(
        Objects.requireNonNull(exchange.venueReturn(), "a retried return").reference(), payoutTimeout.duration()), 0);
      case VENUE_SELL_BACK_FAILED -> Recovery.retried(new ResultWait(
        Objects.requireNonNull(exchange.lastSellBack(), "a retried sell-back").reference(),
        venueOrderTimeout.duration()), 0);
      case VENUE_SELL_BACK_POSTING_FAILED -> Recovery.retried(new ResultWait(exchange.sellBackPostingReference(),
        postingTimeout.duration()), 0);
      case VENUE_RETURN_SHORTFALL_FAILED -> Recovery.retried(Objects.requireNonNull(
        SellBackSettlement.shortfall(exchange.shortfallOrigin()).resultWait()), 0);
      case VENUE_RETURN_SURPLUS_POSTING_FAILED -> Recovery.retried(new ResultWait(exchange.surplusPostingReference(),
        postingTimeout.duration()), 0);
      default -> throw new IllegalStateException("Exchange %s has no retry from %s".formatted(exchange.publicId(),
        stop));
    };
  }

  @Transactional
  public Optional<ResultWait> requestSellBack(UUID exchangeId) {
    var exchange = find(exchangeId);
    var requested = exchange.lastSellBack();
    if (requested != null) {
      log.info("Sell-back already requested exchangeId={} reference={} stage={}", exchangeId, requested.reference(),
        exchange.getCurrentState());
      return Optional.of(new ResultWait(requested.reference(), venueOrderTimeout.duration()));
    }
    var changes = stateUpdater.apply(exchange, exchange.sellBackSteps(clock));
    if (changes.isEmpty()) {
      log.info("Sell-back waits for an address or an order exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return Optional.empty();
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    var sellBack = saved.lastSellBack();
    if (sellBack == null) {
      log.error("No Refund Address for the return of a converted deposit, the Exchange waits for an operator "
        + "exchangeId={}", exchangeId);
      return Optional.empty();
    }
    log.info("Sell-back requested exchangeId={} reference={} amount={}", exchangeId, sellBack.reference(),
      sellBack.amount());
    return Optional.of(new ResultWait(sellBack.reference(), venueOrderTimeout.duration()));
  }

  @Transactional
  public ConversionStep applySellBack(UUID exchangeId, VenueOrderResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.sellBackResultSteps(result, clock));
    if (changes.isEmpty()) {
      log.info("Sell-back result changes nothing exchangeId={} outcome={} stage={}", exchangeId, result.outcome(),
        exchange.getCurrentState());
      return sellBackStepOf(exchange);
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (saved.getCurrentState() == Exchange.Stage.VENUE_SELL_BACK_FAILED) {
      log.error("Sell-back stopped, the Exchange waits for an operator exchangeId={} outcome={} reason={} sold={}",
        exchangeId, result.outcome(), result.failureReason(), result.sold());
    } else {
      log.info("Sell-back result applied exchangeId={} sold={} proceeds={} tradableRemainder={}", exchangeId,
        result.sold(), result.proceeds(), result.tradableRemainder());
    }
    return sellBackStepOf(saved);
  }

  private static ConversionStep sellBackStepOf(Exchange exchange) {
    var sellBack = Objects.requireNonNull(exchange.lastSellBack(), "a sell-back");
    if (sellBack.state() == VenueOrderState.REQUESTED) {
      throw new IllegalStateException("Exchange %s has no reported sell-back".formatted(exchange.publicId()));
    }
    return sellBack.step();
  }

  @Transactional
  public void sellBackTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (!exchange.awaitsSellBack() || exchange.getCurrentState() != Exchange.Stage.VENUE_SELL_BACK_TRIGGERED) {
      log.info("Sell-back timeout changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    var change = exchange.failSellBack(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Sell-back timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      Objects.requireNonNull(exchange.lastSellBack()).reference());
  }

  @Transactional
  public ResultWait requestSellBackPosting(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.VENUE_SELL_BACK_COMPLETED) {
      log.info("Sell-back Posting already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestSellBackPosting(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.sellBackPostingReference(), postingTimeout.duration());
  }

  @Transactional
  public SellBackPostingEnd applySellBackPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.sellBackPostingSteps(reference, outcome, clock));
    if (changes.isEmpty()) {
      log.info("Sell-back Posting result changes nothing exchangeId={} reference={} outcome={} stage={}", exchangeId,
        reference, outcome, exchange.getCurrentState());
      return sellBackPostingEndOf(exchange);
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    var end = sellBackPostingEndOf(saved);
    if (end == SellBackPostingEnd.REFUSED) {
      log.error("Sell-back Posting refused, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
        reference);
    } else if (end == SellBackPostingEnd.REMAINDER_LEFT) {
      log.error("Sell-back left a tradable remainder, the Exchange waits for an operator exchangeId={} "
        + "tradableRemainder={}", exchangeId, Objects.requireNonNull(saved.lastSellBack()).tradableRemainder());
    } else {
      log.info("Sell-back Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
    }
    return end;
  }

  private static SellBackPostingEnd sellBackPostingEndOf(Exchange exchange) {
    return switch (exchange.getCurrentState()) {
      case VENUE_SELL_BACK_FAILED -> SellBackPostingEnd.REMAINDER_LEFT;
      case VENUE_SELL_BACK_POSTING_TRIGGERED, VENUE_SELL_BACK_POSTING_FAILED -> SellBackPostingEnd.REFUSED;
      default -> SellBackPostingEnd.SOLD_BACK;
    };
  }

  @Transactional
  public void sellBackPostingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.VENUE_SELL_BACK_POSTING_TRIGGERED) {
      log.info("Sell-back Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failSellBackPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Sell-back Posting timed out, the Exchange waits for an operator exchangeId={} reference={}",
      exchangeId, exchange.sellBackPostingReference());
  }

  @Transactional
  public SellBackSettlement settleSellBack(UUID exchangeId) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.sellBackSettlementSteps(clock));
    if (changes.isEmpty()) {
      log.info("Sell-back settlement already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return settlementOf(exchange);
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (saved.getCurrentState() == Exchange.Stage.VENUE_RETURN_SHORTFALL_TRIGGERED) {
      log.error("Converted deposit returned for less than it was swept, the write-off waits for an operator "
        + "exchangeId={} shortfall={} origin={}", exchangeId, saved.shortfall(), saved.shortfallOrigin());
    } else {
      log.info("Sell-back surplus to be posted exchangeId={} surplus={} reference={}", exchangeId, saved.surplus(),
        saved.surplusPostingReference());
    }
    return settlementOf(saved);
  }

  private SellBackSettlement settlementOf(Exchange exchange) {
    return switch (exchange.getCurrentState()) {
      case VENUE_RETURN_SHORTFALL_TRIGGERED, VENUE_RETURN_SHORTFALL_FAILED ->
        SellBackSettlement.shortfall(exchange.shortfallOrigin());
      case VENUE_RETURN_SURPLUS_POSTING_TRIGGERED, VENUE_RETURN_SURPLUS_POSTING_FAILED -> SellBackSettlement.surplus(
        new ResultWait(exchange.surplusPostingReference(), postingTimeout.duration()));
      default -> SellBackSettlement.none();
    };
  }

  @Transactional
  public void applyShortfall(UUID exchangeId, String origin, boolean posted) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.shortfallResultSteps(origin, posted, clock));
    if (changes.isEmpty()) {
      log.info("Shortfall result changes nothing exchangeId={} origin={} posted={} stage={}", exchangeId, origin,
        posted, exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (!posted) {
      log.error("Shortfall write-off rejected, the Exchange waits for an operator exchangeId={} origin={}",
        exchangeId, origin);
      return;
    }
    log.info("Shortfall written off exchangeId={} origin={}", exchangeId, origin);
  }

  @Transactional
  public void applySurplusPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.surplusPostingSteps(reference, outcome, clock));
    if (changes.isEmpty()) {
      log.info("Surplus Posting result changes nothing exchangeId={} reference={} outcome={} stage={}", exchangeId,
        reference, outcome, exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Surplus Posting refused, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
        reference);
      return;
    }
    log.info("Surplus Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

  @Transactional
  public void surplusPostingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_TRIGGERED) {
      log.info("Surplus Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failSurplusPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Surplus Posting timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.surplusPostingReference());
  }

  @Transactional
  public Optional<ResultWait> requestVenueReturn(UUID exchangeId) {
    var exchange = find(exchangeId);
    var requested = exchange.venueReturn();
    if (requested != null) {
      log.info("Return from the Venue already requested exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return Optional.of(new ResultWait(requested.reference(), payoutTimeout.duration()));
    }
    var changes = stateUpdater.apply(exchange, exchange.venueReturnSteps(clock));
    if (changes.isEmpty()) {
      log.info("Return from the Venue waits for an address exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return Optional.empty();
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    var venueReturn = saved.venueReturn();
    if (venueReturn == null) {
      log.error("No Refund Address for the return from the Venue, the Exchange waits for an operator exchangeId={}",
        exchangeId);
      return Optional.empty();
    }
    log.info("Return from the Venue requested exchangeId={} reference={} amount={}", exchangeId,
      venueReturn.reference(), venueReturn.amount());
    return Optional.of(new ResultWait(venueReturn.reference(), payoutTimeout.duration()));
  }

  @Transactional
  public PayoutOutcome applyVenueReturn(UUID exchangeId, PayoutResult result) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.venueReturnResultSteps(result, clock));
    if (changes.isEmpty()) {
      log.info("Return result changes nothing exchangeId={} outcome={} stage={}", exchangeId, result.outcome(),
        exchange.getCurrentState());
      return venueReturnOutcomeOf(exchange);
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (result.outcome() == PayoutOutcome.FAILED) {
      log.error("Return from the Venue failed, the Exchange waits for an operator exchangeId={} reference={} "
        + "reason={}", exchangeId, Objects.requireNonNull(exchange.venueReturn()).reference(),
        result.failureReason());
    } else {
      log.info("Return result applied exchangeId={} transactionHash={} fee={}", exchangeId,
        result.transactionHash(), result.fee());
    }
    return venueReturnOutcomeOf(saved);
  }

  private static PayoutOutcome venueReturnOutcomeOf(Exchange exchange) {
    var venueReturn = exchange.venueReturn();
    if (venueReturn == null || venueReturn.state() == TransferState.REQUESTED) {
      throw new IllegalStateException("Exchange %s has no reported return".formatted(exchange.publicId()));
    }
    return venueReturn.state() == TransferState.COMPLETED ? PayoutOutcome.COMPLETED : PayoutOutcome.FAILED;
  }

  @Transactional
  public void venueReturnTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.VENUE_RETURN_TRIGGERED) {
      log.info("Return timeout changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    var change = exchange.failVenueReturn(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Return from the Venue timed out, the Exchange waits for an operator exchangeId={} reference={}",
      exchangeId, Objects.requireNonNull(exchange.venueReturn()).reference());
  }

  @Transactional
  public ResultWait requestVenueReturnPosting(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.hasBeen(Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED)) {
      log.info("Return Posting already requested exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
    } else {
      var change = exchange.requestVenueReturnPosting(clock);
      exchanges.save(change.exchange());
      eventPublisher.publish(change.event());
      logStageChanges(exchange, List.of(change));
    }
    return new ResultWait(exchange.referenceOf(Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED),
      postingTimeout.duration());
  }

  @Transactional
  public void applyVenueReturnPosting(UUID exchangeId, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.venueReturnPostingSteps(outcome, clock));
    if (changes.isEmpty()) {
      log.info("Return Posting result changes nothing exchangeId={} outcome={} stage={}", exchangeId, outcome,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (outcome == PostingOutcome.REFUSED) {
      log.error("Return Posting refused, an operator must record it exchangeId={} reference={}", exchangeId,
        exchange.referenceOf(Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED));
      return;
    }
    log.info("Return Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

  @Transactional
  public void venueReturnPostingTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.getCurrentState() != Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED) {
      log.info("Return Posting timeout changes nothing exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return;
    }
    var change = exchange.failVenueReturnPosting(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Return Posting timed out, an operator must record it exchangeId={} reference={}", exchangeId,
      exchange.referenceOf(Exchange.Stage.VENUE_RETURN_POSTING_TRIGGERED));
  }

  public Optional<ResultWait> refundWait(Exchange exchange) {
    if (!refundTransferRequested(exchange)) {
      return Optional.empty();
    }
    return Optional.of(new ResultWait(exchange.refundReference(), refundTimeout.duration()));
  }

  private static boolean refundTransferRequested(Exchange exchange) {
    return exchange.refundReason() != null && exchange.hasBeen(exchange.refundStage());
  }

  @Transactional
  public Optional<ResultWait> requestRefund(UUID exchangeId, RefundReason reason, @Nullable CryptoAmount feeEstimate) {
    var exchange = find(exchangeId);
    if (exchange.isRefundDecided()) {
      log.info("Refund already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return refundWait(exchange);
    }
    requireCoinsAtTheirSource(exchange);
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

  public ResultWait refundScreeningWait(Exchange exchange) {
    var screening = Objects.requireNonNull(exchange.refundScreening(), "a refund screening");
    return new ResultWait(screening.reference(), screeningTimeout.duration());
  }

  @Transactional
  public RefundScreeningStart requestRefundScreening(UUID exchangeId, RefundReason reason) {
    var exchange = find(exchangeId);
    if (exchange.screensAddressOnFile()) {
      log.info("Refund screening already requested exchangeId={} reference={}", exchangeId,
        Objects.requireNonNull(exchange.refundScreening()).reference());
      return RefundScreeningStart.screening(refundScreeningWait(exchange));
    }
    if (exchange.isRefundDecided()) {
      log.info("Refund already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return startOf(refundWait(exchange));
    }
    if (exchange.refundAddress() == null) {
      return startOf(stopWithoutRefundAddress(exchangeId, reason));
    }
    requireCoinsAtTheirSource(exchange);
    var changes = stateUpdater.apply(exchange, exchange.refundScreeningSteps(reason, clock));
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    var wait = refundScreeningWait(saved);
    log.info("Refund Address screening requested exchangeId={} reference={}", exchangeId, wait.reference());
    return RefundScreeningStart.screening(wait);
  }

  @Transactional
  public RefundScreeningStart requestVenueReturnScreening(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (exchange.screensAddressOnFile()) {
      log.info("Return screening already requested exchangeId={} reference={}", exchangeId,
        Objects.requireNonNull(exchange.refundScreening()).reference());
      return RefundScreeningStart.screening(refundScreeningWait(exchange));
    }
    var changes = stateUpdater.apply(exchange, exchange.venueReturnScreeningSteps(clock));
    if (changes.isEmpty()) {
      var requested = exchange.venueReturn();
      if (requested != null && !SCREENING_STAGES.contains(exchange.getCurrentState())) {
        log.info("Return from the Venue already requested exchangeId={} stage={}", exchangeId,
          exchange.getCurrentState());
        return RefundScreeningStart.refundRequested(venueReturnWait(requested));
      }
      log.info("Return from the Venue waits for an address or an order exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return RefundScreeningStart.none();
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (saved.getCurrentState() != Exchange.Stage.REFUND_SCREENING_TRIGGERED) {
      log.error("No Refund Address for the return from the Venue, the Exchange waits for an operator exchangeId={}",
        exchangeId);
      return RefundScreeningStart.none();
    }
    var wait = refundScreeningWait(saved);
    log.info("Refund Address screening requested before the return exchangeId={} reference={}", exchangeId,
      wait.reference());
    return RefundScreeningStart.screening(wait);
  }

  private ResultWait venueReturnWait(VenueReturnTransfer venueReturn) {
    return new ResultWait(venueReturn.reference(), payoutTimeout.duration());
  }

  private static RefundScreeningStart startOf(Optional<ResultWait> refundWait) {
    return refundWait.map(RefundScreeningStart::refundRequested).orElseGet(RefundScreeningStart::none);
  }

  @Transactional
  public RefundScreeningEnd applyRefundScreening(UUID exchangeId, String reference, ScreeningDecision decision,
    @Nullable CryptoAmount feeEstimate) {
    var exchange = find(exchangeId);
    if (exchange.refundScreeningDecided(reference)) {
      log.info("Refund screening decision already applied exchangeId={} reference={} stage={}", exchangeId,
        reference, exchange.getCurrentState());
      return endOf(exchange);
    }
    var changes = stateUpdater.apply(exchange, exchange.refundScreeningDecisionSteps(reference, decision,
      feeEstimate, clock));
    if (changes.isEmpty()) {
      log.info("Refund screening decision changes nothing exchangeId={} reference={} decision={} stage={}",
        exchangeId, reference, decision, exchange.getCurrentState());
      return RefundScreeningEnd.ignored();
    }
    var saved = exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    if (decision != ScreeningDecision.PROCEED) {
      log.error("Refund Address screening stopped the refund, the Exchange waits for an operator exchangeId={} "
        + "reference={} decision={}", exchangeId, reference, decision);
    } else {
      log.info("Refund Address screening proceeds exchangeId={} reference={} stage={}", exchangeId, reference,
        saved.getCurrentState());
    }
    return endOf(saved);
  }

  private RefundScreeningEnd endOf(Exchange exchange) {
    var screening = Objects.requireNonNull(exchange.refundScreening(), "a refund screening");
    if (screening.state() == RefundScreeningState.STOPPED) {
      return RefundScreeningEnd.stopped();
    }
    if (exchange.returnsFromTheVenue()) {
      var venueReturn = Objects.requireNonNull(exchange.venueReturn(), "a screened return");
      return RefundScreeningEnd.refundRequested(venueReturnWait(venueReturn));
    }
    return refundWait(exchange).map(RefundScreeningEnd::refundRequested).orElseGet(RefundScreeningEnd::unavailable);
  }

  @Transactional
  public void refundScreeningTimedOut(UUID exchangeId, String reference) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.refundScreeningTimeoutSteps(reference, clock));
    if (changes.isEmpty()) {
      log.info("Refund screening timeout changes nothing exchangeId={} reference={} stage={}", exchangeId, reference,
        exchange.getCurrentState());
      return;
    }
    exchanges.save(changes.getLast().exchange());
    changes.forEach(change -> eventPublisher.publish(change.event()));
    logStageChanges(exchange, changes);
    log.error("Refund Address screening timed out, the Exchange waits for an operator exchangeId={} reference={}",
      exchangeId, reference);
  }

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
    requireCoinsAtTheirSource(exchange);
    var change = exchange.stopWithoutRefundAddress(reason, clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.info("No Refund Address on file, the Exchange waits for the Guest's Refund Address exchangeId={} reason={}",
      exchangeId, reason);
    return Optional.empty();
  }

  @Transactional(readOnly = true)
  public ReviewOutcome reviewOutcome(UUID exchangeId) {
    var outcome = find(exchangeId).reviewOutcome();
    log.info("Review outcome read exchangeId={} outcome={}", exchangeId, outcome);
    return outcome;
  }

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
    exchange.extraDepositsToldOfRefundAddress(saved).forEach(eventPublisher::publish);
    if (saved.holdsALateRefundAddress()) {
      log.error("Refund Address held after the move to the holding wallet, the Exchange waits for an operator "
        + "exchangeId={} stage={}", exchangeId, saved.getCurrentState());
    } else {
      log.info("Refund Address given exchangeId={}", exchangeId);
    }
    return saved;
  }

  @Transactional
  public Optional<ResultWait> refundUnrequested(UUID exchangeId, RefundReason reason, String cause) {
    var exchange = find(exchangeId);
    if (exchange.isRefundDecided()) {
      log.info("Refund already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return refundWait(exchange);
    }
    if (exchange.getCurrentState() == Exchange.Stage.REFUND_FAILED) {
      endFailedRestart(exchange);
      log.error("Refund could not be requested again, the Exchange waits for an operator exchangeId={} cause={}",
        exchangeId, cause);
      return Optional.empty();
    }
    if (!refundWasDue(exchange)) {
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

  private void endFailedRestart(Exchange exchange) {
    if (exchange.restartRunning()) {
      var change = exchange.restartFailed(clock);
      exchanges.save(change.exchange());
      logStageChanges(exchange, List.of(change));
    }
  }

  private static boolean refundWasDue(Exchange exchange) {
    return screenedOrReleased(exchange) || exchange.getCurrentState() == Exchange.Stage.DEPOSIT_REFUSED
      || refundAddressGivenInRefundPending(exchange) || guestDidNotApproveFreshEstimate(exchange)
      || exchange.awaitsRefundOrder()
      || (exchange.getCurrentState() == Exchange.Stage.HOLDING_MOVE_FAILED && exchange.refundAddress() != null)
      || (exchange.getCurrentState() == Exchange.Stage.SWEEP_FAILED && exchange.restartRunning())
      || exchange.getCurrentState() == Exchange.Stage.REFUND_SCREENING_TRIGGERED
      || exchange.getCurrentState() == Exchange.Stage.REFUND_SCREENING_FAILED;
  }

  private static void requireCoinsAtTheirSource(Exchange exchange) {
    var sweep = exchange.sweep();
    var move = exchange.holdingMove();
    var sweepUnderWay = sweep != null && sweep.state() != TransferState.FAILED;
    var moveUnderWay = move != null && move.state() == TransferState.REQUESTED;
    if (sweepUnderWay || moveUnderWay) {
      log.info("Sweep or move under way, the refund waits for its result exchangeId={} stage={}",
        exchange.publicId(), exchange.getCurrentState());
      throw ConcurrentChangeException.ofCoinsLeavingTheDepositAddress(exchange.publicId());
    }
  }

  private static boolean refundAddressGivenInRefundPending(Exchange exchange) {
    return exchange.getCurrentState() == Exchange.Stage.REFUND_ADDRESS_MISSING
      || exchange.getCurrentState() == Exchange.Stage.HOLDING_POSTING_COMPLETED
      || exchange.getCurrentState() == Exchange.Stage.HOLDING_POSTING_FAILED;
  }

  private static boolean guestDidNotApproveFreshEstimate(Exchange exchange) {
    return awaitsApprovalAnsweredWith(exchange, ApprovalAnswer.DECLINED)
      || awaitsApprovalAnsweredWith(exchange, ApprovalAnswer.TIMED_OUT);
  }

  private static boolean awaitsApprovalAnsweredWith(Exchange exchange, ApprovalAnswer answer) {
    var approval = exchange.approval();
    return exchange.getCurrentState() == Exchange.Stage.AWAITING_APPROVAL && approval != null
      && approval.answer() == answer;
  }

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
        exchange.refundReference());
      return;
    }
    log.info("Refund result applied exchangeId={} outcome={} transactionHash={}", exchangeId, result.outcome(),
      result.transactionHash());
  }

  @Transactional
  public void refundTimedOut(UUID exchangeId) {
    var exchange = find(exchangeId);
    if (!awaitsRefundResult(exchange)) {
      log.info("Refund timeout changes nothing exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return;
    }
    var change = exchange.failRefund(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    logStageChanges(exchange, List.of(change));
    log.error("Refund timed out, the Exchange waits for an operator exchangeId={} reference={}", exchangeId,
      exchange.refundReference());
  }

  private static boolean awaitsRefundResult(Exchange exchange) {
    return exchange.refundReason() != null && exchange.getCurrentState() == exchange.refundStage();
  }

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
    return new ResultWait(exchange.refundPostingReference(), postingTimeout.duration());
  }

  @Transactional
  public void applyRefundPosting(UUID exchangeId, String reference, PostingOutcome outcome) {
    var exchange = find(exchangeId);
    var changes = stateUpdater.apply(exchange, exchange.refundPostingSteps(reference, outcome, clock));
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
        reference);
      return;
    }
    log.info("Refund Posting result applied exchangeId={} outcome={}", exchangeId, outcome);
  }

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
      exchange.refundPostingReference());
  }

  public HoldingMoveStart holdingMoveStart(Exchange exchange) {
    if (exchange.holdingMove() != null) {
      return HoldingMoveStart.requested(holdingMoveWait(exchange));
    }
    if (exchange.getCurrentState() == Exchange.Stage.HOLDING_MOVE_FAILED) {
      return HoldingMoveStart.stopped();
    }
    if (stoppedAsTooSmallToMove(exchange)) {
      return HoldingMoveStart.nothingToMove();
    }
    return HoldingMoveStart.addressOnFile();
  }

  private static boolean stoppedAsTooSmallToMove(Exchange exchange) {
    return exchange.getCurrentState() == Exchange.Stage.REFUND_UNAVAILABLE && exchange.refundAddress() == null;
  }

  private static boolean leftRefundAddressMissing(Exchange exchange) {
    return exchange.getCurrentState() != Exchange.Stage.REFUND_ADDRESS_MISSING;
  }

  @Transactional
  public HoldingMoveStart requestHoldingMove(UUID exchangeId, @Nullable CryptoAmount feeEstimate) {
    var exchange = find(exchangeId);
    if (leftRefundAddressMissing(exchange)) {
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

  @Transactional
  public HoldingMoveStart holdingMoveUnrequested(UUID exchangeId, String cause) {
    var exchange = find(exchangeId);
    if (leftRefundAddressMissing(exchange)) {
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
        exchangeId, exchange.holdingMoveReference());
      return false;
    }
    log.info("Move result applied exchangeId={} outcome={} transactionHash={}", exchangeId, result.outcome(),
      result.transactionHash());
    return true;
  }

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
      exchangeId, exchange.holdingMoveReference());
  }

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
    return new ResultWait(exchange.holdingMoveReference(), refundTimeout.duration());
  }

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

  @Transactional
  public void releaseAddress(UUID exchangeId) {
    var exchange = find(exchangeId);
    var recorded = exchange.depositAddressCooldown();
    if (recorded != null && recorded.isReleased()) {
      log.info("Deposit Address release already requested exchangeId={} releasedAt={}", exchangeId,
        recorded.releasedAt());
      return;
    }
    if (recorded != null && recorded.isHeld()) {
      log.info("Deposit Address already kept for an open extra deposit exchangeId={} transferId={}", exchangeId,
        recorded.heldBy());
      return;
    }
    if (recorded != null && clock.instant().isBefore(recorded.endsAt()) && exchange.cooldownEndMovedByADeposit()) {
      log.info("Deposit Address cooldown not ended; a cooldown deposit's Workflow releases the address "
        + "exchangeId={} endsAt={}", exchangeId, recorded.endsAt());
      return;
    }
    var change = exchange.releaseAddress(clock);
    exchanges.save(change.exchange());
    eventPublisher.publish(change.event());
    if (change.event() == null) {
      log.warn("Deposit Address kept for an open extra deposit exchangeId={} transferId={}", exchangeId,
        Objects.requireNonNull(change.exchange().depositAddressCooldown()).heldBy());
      return;
    }
    log.info("Deposit Address release requested exchangeId={}", exchangeId);
  }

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
    log.info("Deposit changes nothing exchangeId={} transferId={} confirmations={} reason={}", exchange.publicId(),
      seen.transferId(), seen.confirmations(), fit);
  }
}
