package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryKind;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningStart;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Async;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

public class ExchangeWorkflowImpl implements ExchangeWorkflow {

  static final String EXTRA_DEPOSIT_REPORTS = "extra-deposit-reports";
  static final int RECORDS_LATER_DEPOSITS = 1;
  static final String REFUND_SCREENING = "refund-screening";
  static final int SCREENS_REFUNDS = 1;
  static final String VENUE_RETURN_SCREENING = "venue-return-screening";
  static final int SCREENS_VENUE_RETURNS = 1;
  static final String CONVERTED_RETURNS = "converted-returns";
  static final int RETURNS_CONVERTED_DEPOSITS = 1;
  static final String PART_CONVERTED_RETURNS = "part-converted-returns";
  static final int RETURNS_PART_CONVERTED_DEPOSITS = 1;
  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
    .setStartToCloseTimeout(Duration.ofSeconds(30))
    .setRetryOptions(RetryOptions.newBuilder()
      .setInitialInterval(Duration.ofSeconds(1))
      .setMaximumInterval(Duration.ofMinutes(1))
      .build())
    .build();
  static final int SWEEP_REQUEST_ATTEMPTS = 10;
  private static final ActivityOptions SWEEP_REQUEST = ActivityOptions.newBuilder(ACTIVITY)
    .setRetryOptions(RetryOptions.newBuilder(ACTIVITY.getRetryOptions())
      .setMaximumAttempts(SWEEP_REQUEST_ATTEMPTS)
      .setDoNotRetry(VenueServiceClientException.class.getName(), VenueServiceResponseException.class.getName())
      .build())
    .build();
  static final int REFUND_REQUEST_ATTEMPTS = 10;
  private static final ActivityOptions FEE_ESTIMATE_REQUEST = ActivityOptions.newBuilder(ACTIVITY)
    .setRetryOptions(RetryOptions.newBuilder(ACTIVITY.getRetryOptions())
      .setMaximumAttempts(REFUND_REQUEST_ATTEMPTS)
      .setDoNotRetry(DependencyRefusedException.class.getName())
      .build())
    .build();

  private final DepositActivities activities = Workflow.newActivityStub(DepositActivities.class, ACTIVITY);
  private final PostingActivities posting = Workflow.newActivityStub(PostingActivities.class, ACTIVITY);
  private final ScreeningActivities screening = Workflow.newActivityStub(ScreeningActivities.class, ACTIVITY);
  private final SweepActivities sweep = Workflow.newActivityStub(SweepActivities.class, ACTIVITY);
  private final SweepActivities sweepRequest = Workflow.newActivityStub(SweepActivities.class, SWEEP_REQUEST);
  private final RefundActivities refunds = Workflow.newActivityStub(RefundActivities.class, ACTIVITY);
  private final RefundActivities refundRequest = Workflow.newActivityStub(RefundActivities.class, FEE_ESTIMATE_REQUEST);
  private final RefundScreeningActivities refundScreening = Workflow.newActivityStub(RefundScreeningActivities.class,
    ACTIVITY);
  private final RefundScreeningActivities refundScreeningDecision = Workflow.newActivityStub(
    RefundScreeningActivities.class, FEE_ESTIMATE_REQUEST);
  private final RefundPostingActivities refundPosting = Workflow.newActivityStub(RefundPostingActivities.class,
    ACTIVITY);
  private final VenueCreditActivities venueCredit = Workflow.newActivityStub(VenueCreditActivities.class, ACTIVITY);
  private final SweepPostingActivities sweepPosting = Workflow.newActivityStub(SweepPostingActivities.class,
    ACTIVITY);
  private final VenueOrderActivities venueOrders = Workflow.newActivityStub(VenueOrderActivities.class, ACTIVITY);
  private final VenueOrderPostingActivities venueOrderPosting = Workflow.newActivityStub(
    VenueOrderPostingActivities.class, ACTIVITY);
  private final PayoutActivities payouts = Workflow.newActivityStub(PayoutActivities.class, ACTIVITY);
  private final PayoutPostingActivities payoutPosting = Workflow.newActivityStub(PayoutPostingActivities.class,
    ACTIVITY);
  private final ApprovalActivities approvals = Workflow.newActivityStub(ApprovalActivities.class, ACTIVITY);
  private final CooldownActivities cooldown = Workflow.newActivityStub(CooldownActivities.class, ACTIVITY);
  private final HoldingActivities holding = Workflow.newActivityStub(HoldingActivities.class, ACTIVITY);
  private final HoldingActivities holdingRequest = Workflow.newActivityStub(HoldingActivities.class,
    FEE_ESTIMATE_REQUEST);
  private final HoldingPostingActivities holdingPosting = Workflow.newActivityStub(HoldingPostingActivities.class,
    ACTIVITY);
  private final RecoveryActivities recovery = Workflow.newActivityStub(RecoveryActivities.class, ACTIVITY);
  private final ReturnActivities returns = Workflow.newActivityStub(ReturnActivities.class, ACTIVITY);
  private final Deque<DepositReport> reports = new ArrayDeque<>();
  private final Map<String, DepositSignal> latestSeen = new LinkedHashMap<>();
  private final Set<String> droppedTransfers = new HashSet<>();
  private final Set<String> recordedTransfers = new HashSet<>();
  private final SequencedSet<String> transfersKeepingTheAddress = new LinkedHashSet<>();
  private final List<PostingSignal> postingResults = new ArrayList<>();
  private final List<ScreeningSignal> screeningResults = new ArrayList<>();
  private final List<AddressScreeningSignal> addressScreenings = new ArrayList<>();
  private final List<TransferSignal> transferResults = new ArrayList<>();
  private final List<CreditSignal> credits = new ArrayList<>();
  private final List<VenueOrderSignal> venueOrderResults = new ArrayList<>();
  private final List<PayoutSignal> payoutResults = new ArrayList<>();
  private final List<ShortfallSignal> shortfallResults = new ArrayList<>();
  private final List<Promise<Void>> pendingPostings = new ArrayList<>();
  private boolean refundAddressGiven;
  private int refundAddresses;
  private boolean approvalAnswered;
  private boolean reviewDecided;
  private int recoveryOrders;
  private int recoveryOrdersHandled;
  @Nullable
  private Boolean screensRefunds;
  @Nullable
  private Boolean screensVenueReturns;

  @Override
  public void run(ExchangeWorkflowStart start) {
    runSteps(start);
    Promise.allOf(pendingPostings).get();
  }

  private void runSteps(ExchangeWorkflowStart start) {
    var exchangeId = start.exchangeId();
    var progress = DepositProgress.WAITING;
    var deadline = start.depositDeadline();
    var inLateDepositWindow = false;
    @Nullable
    DepositSignal applied = null;
    while (progress != DepositProgress.CONFIRMED) {
      if (progress == DepositProgress.WAITING && !awaitReportUntil(deadline)) {
        if (inLateDepositWindow) {
          keepOtherTransfersSeen(null);
          Async.procedure(() -> followReportsOnceTheDepositWaitEnded(exchangeId, null));
          coolDown(exchangeId);
          return;
        }
        deadline = activities.expire(exchangeId);
        inLateDepositWindow = true;
        continue;
      }
      Workflow.await(() -> !reports.isEmpty());
      switch (reports.removeFirst()) {
        case DepositDroppedSignal drop -> {
          var before = progress;
          progress = applyDrop(exchangeId, drop, progress);
          var waitingForADepositAgain = before != DepositProgress.WAITING && progress == DepositProgress.WAITING;
          if (waitingForADepositAgain) {
            applied = null;
            deadline = start.depositDeadline();
            inLateDepositWindow = false;
            applyAgainOtherTransfersSeen();
          }
        }
        case DepositSignal deposit -> {
          latestSeen.merge(deposit.transferId(), deposit,
            (earlier, later) -> later.isNoNewerThan(earlier) ? earlier : later);
          if (wasDropped(deposit.transferId()) || isStale(deposit, applied)) {
            continue;
          }
          progress = activities.recordDeposit(exchangeId, deposit);
          recordedTransfers.add(deposit.transferId());
          applied = deposit;
        }
      }
    }
    var depositTransferId = Objects.requireNonNull(applied, "the confirmed deposit").transferId();
    var recordsLaterDeposits = Workflow.getVersion(EXTRA_DEPOSIT_REPORTS, Workflow.DEFAULT_VERSION,
      RECORDS_LATER_DEPOSITS) == RECORDS_LATER_DEPOSITS;
    if (recordsLaterDeposits) {
      Async.procedure(() -> recordReportsOnceTheDepositIsConfirmed(exchangeId, depositTransferId));
    } else {
      keepOtherTransfersSeen(depositTransferId);
      Async.procedure(() -> followReportsOnceTheDepositWaitEnded(exchangeId, depositTransferId));
    }
    post(exchangeId);
    if (screen(exchangeId) != ScreeningDecision.PROCEED) {
      Workflow.await(() -> reviewDecided);
      if (screening.reviewOutcome(exchangeId) == ReviewOutcome.REFUND) {
        refundAndCoolDown(exchangeId, RefundReason.REVIEW_REFUSED);
        return;
      }
    }
    if (!checkAndSweep(exchangeId)) {
      return;
    }
    awaitVenueCredit(exchangeId);
    postSweep(exchangeId);
    var conversion = convert(exchangeId);
    if (conversion == RecoveryKind.RETURN) {
      returnFromTheVenue(exchangeId);
      return;
    }
    if (conversion == RecoveryKind.SELL_BACK) {
      Workflow.getVersion(PART_CONVERTED_RETURNS, Workflow.DEFAULT_VERSION, RETURNS_PART_CONVERTED_DEPOSITS);
      returnConvertedDeposit(exchangeId);
      return;
    }
    if (payOut(exchangeId)) {
      returnConvertedDeposit(exchangeId);
      return;
    }
    postPayout(exchangeId);
    coolDown(exchangeId);
  }

  private void refundAndCoolDown(UUID exchangeId, RefundReason reason) {
    if (refund(exchangeId, reason) == RefundEnd.POSTED) {
      coolDown(exchangeId);
    }
  }

  private boolean checkAndSweep(UUID exchangeId) {
    while (true) {
      var check = checkAmountReceived(exchangeId);
      if (check != null && check.check() == AmountCheck.OUTSIDE_LIMITS) {
        refundAndCoolDown(exchangeId, RefundReason.AMOUNT_OUTSIDE_LIMITS);
        return false;
      }
      if (check != null && check.check() == AmountCheck.DRIFTED) {
        var answer = awaitApproval(exchangeId, Objects.requireNonNull(check.approvalDeadline()));
        if (answer != ApprovalAnswer.APPROVED) {
          refundAndCoolDown(exchangeId, answer == ApprovalAnswer.DECLINED
            ? RefundReason.ESTIMATE_DECLINED
            : RefundReason.APPROVAL_TIMED_OUT);
          return false;
        }
      }
      var end = settleSweep(exchangeId, check == null ? null : requestSweep(exchangeId));
      if (end == null) {
        return true;
      }
      if (end == RecoveryKind.REFUND) {
        refundAndCoolDown(exchangeId, RefundReason.EXCHANGE_FAILED);
        return false;
      }
    }
  }

  private @Nullable RecoveryKind settleSweep(UUID exchangeId, @Nullable ResultWait requested) {
    var wait = requested;
    if (wait == null) {
      var next = awaitRecovery(exchangeId, Exchange.Stage.SWEEP_FAILED);
      if (next.kind() != RecoveryKind.RETRIED) {
        return next.kind();
      }
      wait = Objects.requireNonNull(next.resultWait());
    }
    return untilApplied(exchangeId, Exchange.Stage.SWEEP_FAILED, wait, 0, transferResults, TransferSignal::answers,
      number -> sweep.sweepTimedOut(exchangeId),
      (number, result) -> {
        sweep.applySweep(exchangeId, result);
        return result.outcome() == TransferOutcome.COMPLETED ? true : null;
      }).end();
  }

  private void coolDown(UUID exchangeId) {
    keepOrRelease(exchangeId, cooldown.startCooldown(exchangeId));
  }

  private void keepOrRelease(UUID exchangeId, Instant endsAt) {
    var untilEnd = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), endsAt);
    if (untilEnd.isPositive()) {
      Workflow.await(untilEnd, this::anotherTransferKeepsTheAddress);
    }
    awaitQueuedReportsFollowed();
    if (anotherTransferKeepsTheAddress()) {
      cooldown.holdAddress(exchangeId, transfersKeepingTheAddress.getFirst());
    } else {
      cooldown.releaseAddress(exchangeId);
    }
  }

  private boolean anotherTransferKeepsTheAddress() {
    return !transfersKeepingTheAddress.isEmpty();
  }

  private void awaitQueuedReportsFollowed() {
    Workflow.await(reports::isEmpty);
  }

  private boolean payOut(UUID exchangeId) {
    var wait = payouts.requestPayout(exchangeId);
    if (wait == null) {
      var next = awaitRecovery(exchangeId, Exchange.Stage.PAYOUT_FAILED);
      if (next.kind() == RecoveryKind.RETURN) {
        return true;
      }
      wait = Objects.requireNonNull(next.resultWait());
    }
    return untilApplied(exchangeId, Exchange.Stage.PAYOUT_FAILED, wait, 0, payoutResults, PayoutSignal::answers,
      number -> payouts.payoutTimedOut(exchangeId),
      (number, result) -> payouts.applyPayout(exchangeId, result) == PayoutOutcome.COMPLETED ? true : null)
      .returned();
  }

  private void returnConvertedDeposit(UUID exchangeId) {
    Workflow.getVersion(CONVERTED_RETURNS, Workflow.DEFAULT_VERSION, RETURNS_CONVERTED_DEPOSITS);
    sellBack(exchangeId, requestSellBack(exchangeId));
    settleSellBack(exchangeId);
    screenAndSendVenueReturn(exchangeId);
    postVenueReturn(exchangeId);
    coolDown(exchangeId);
  }

  private ResultWait requestSellBack(UUID exchangeId) {
    var addressesHandled = refundAddresses;
    var wait = returns.requestSellBack(exchangeId);
    while (wait == null) {
      var handled = addressesHandled;
      Workflow.await(() -> refundAddresses > handled || hasNewRecoveryOrder());
      addressesHandled = refundAddresses;
      recoveryOrdersHandled = recoveryOrders;
      wait = returns.requestSellBack(exchangeId);
    }
    return wait;
  }

  private void sellBack(UUID exchangeId, ResultWait firstWait) {
    var wait = firstWait;
    while (true) {
      untilApplied(exchangeId, Exchange.Stage.VENUE_SELL_BACK_FAILED, wait, 0, venueOrderResults,
        VenueOrderSignal::answers, number -> returns.sellBackTimedOut(exchangeId),
        (number, result) -> returns.applySellBack(exchangeId, result).posts() ? true : null);
      if (postSellBack(exchangeId) == SellBackPostingEnd.SOLD_BACK) {
        return;
      }
      wait = Objects.requireNonNull(awaitRecovery(exchangeId, Exchange.Stage.VENUE_SELL_BACK_FAILED).resultWait());
    }
  }

  private @Nullable SellBackPostingEnd postSellBack(UUID exchangeId) {
    var wait = returns.requestSellBackPosting(exchangeId);
    return untilApplied(exchangeId, Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED, wait, 0, postingResults,
      PostingSignal::answers, number -> returns.sellBackPostingTimedOut(exchangeId),
      (number, result) -> {
        var end = returns.applySellBackPosting(exchangeId, result.reference(), result.outcome());
        return end == SellBackPostingEnd.REFUSED ? null : end;
      }).value();
  }

  private void settleSellBack(UUID exchangeId) {
    var settlement = returns.settleSellBack(exchangeId);
    switch (settlement.kind()) {
      case SHORTFALL -> awaitShortfall(exchangeId, Objects.requireNonNull(settlement.resultWait()).reference());
      case SURPLUS -> untilApplied(exchangeId, Exchange.Stage.VENUE_RETURN_SURPLUS_POSTING_FAILED,
        Objects.requireNonNull(settlement.resultWait()), 0, postingResults, PostingSignal::answers,
        number -> returns.surplusPostingTimedOut(exchangeId),
        (number, result) -> {
          returns.applySurplusPosting(exchangeId, result.reference(), result.outcome());
          return result.outcome() == PostingOutcome.POSTED ? true : null;
        });
      case NONE -> {
      }
    }
  }

  private void awaitShortfall(UUID exchangeId, String firstOrigin) {
    var origin = firstOrigin;
    while (true) {
      var awaited = origin;
      Predicate<ShortfallSignal> answers = result -> result.answers(awaited);
      Workflow.await(() -> first(shortfallResults, answers).isPresent());
      var posted = first(shortfallResults, answers).orElseThrow().posted();
      returns.applyShortfall(exchangeId, awaited, posted);
      if (posted) {
        return;
      }
      origin = Objects.requireNonNull(awaitRecovery(exchangeId, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED)
        .resultWait()).reference();
    }
  }

  private void postPayout(UUID exchangeId) {
    var wait = payoutPosting.requestPayoutPosting(exchangeId);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> payoutPosting.payoutPostingTimedOut(exchangeId)).outcome();
    payoutPosting.applyPayoutPosting(exchangeId, outcome);
  }

  /**
   * Converts the deposit, and answers {@code null} once it is converted, or the kind of return that ended it.
   */
  private @Nullable RecoveryKind convert(UUID exchangeId) {
    var number = 1;
    var wait = venueOrders.requestVenueOrder(exchangeId, number);
    while (true) {
      if (wait == null) {
        var atTheCap = awaitRecovery(exchangeId, Exchange.Stage.VENUE_ORDER_FAILED);
        if (endsTheConversion(atTheCap.kind())) {
          return atTheCap.kind();
        }
        wait = Objects.requireNonNull(atTheCap.resultWait());
        number = atTheCap.number();
      }
      var end = untilApplied(exchangeId, Exchange.Stage.VENUE_ORDER_FAILED, wait, number, venueOrderResults,
        VenueOrderSignal::answers, order -> venueOrders.venueOrderTimedOut(exchangeId, order),
        (order, result) -> {
          var step = venueOrders.applyVenueOrder(exchangeId, order, result);
          return step == ConversionStep.STOP ? null : step;
        });
      if (endsTheConversion(end.end())) {
        return end.end();
      }
      number = end.number();
      var step = Objects.requireNonNull(end.value());
      if (step.posts()) {
        postVenueOrder(exchangeId, number);
      }
      if (!step.reprices()) {
        return null;
      }
      number++;
      wait = venueOrders.requestVenueOrder(exchangeId, number);
    }
  }

  private static boolean endsTheConversion(@Nullable RecoveryKind kind) {
    return kind == RecoveryKind.RETURN || kind == RecoveryKind.SELL_BACK;
  }

  private void postVenueOrder(UUID exchangeId, int number) {
    var wait = venueOrderPosting.requestVenueOrderPosting(exchangeId, number);
    untilApplied(exchangeId, Exchange.Stage.VENUE_ORDER_POSTING_FAILED, wait, number, postingResults,
      PostingSignal::answers, order -> venueOrderPosting.venueOrderPostingTimedOut(exchangeId, order),
      (order, result) -> {
        venueOrderPosting.applyVenueOrderPosting(exchangeId, order, result.reference(), result.outcome());
        return result.outcome() == PostingOutcome.POSTED ? true : null;
      });
  }

  private void returnFromTheVenue(UUID exchangeId) {
    if (screensVenueReturns == null) {
      screensVenueReturns = Workflow.getVersion(VENUE_RETURN_SCREENING, Workflow.DEFAULT_VERSION,
        SCREENS_VENUE_RETURNS) == SCREENS_VENUE_RETURNS;
    }
    if (screensVenueReturns) {
      screenAndSendVenueReturn(exchangeId);
    } else {
      sendVenueReturn(exchangeId);
    }
    postVenueReturn(exchangeId);
    coolDown(exchangeId);
  }

  private void screenAndSendVenueReturn(UUID exchangeId) {
    while (true) {
      var addressesHandled = refundAddresses;
      var wait = screenAndSend(exchangeId, null);
      while (wait == null) {
        var handled = addressesHandled;
        Workflow.await(() -> refundAddresses > handled || hasNewRecoveryOrder());
        addressesHandled = refundAddresses;
        recoveryOrdersHandled = recoveryOrders;
        wait = screenAndSend(exchangeId, null);
      }
      var end = untilApplied(exchangeId, Exchange.Stage.VENUE_RETURN_FAILED, wait, 0, payoutResults,
        PayoutSignal::answers, number -> returns.venueReturnTimedOut(exchangeId),
        (number, result) -> returns.applyVenueReturn(exchangeId, result) == PayoutOutcome.COMPLETED ? true : null);
      if (end.end() != RecoveryKind.RESTART) {
        return;
      }
    }
  }

  private void sendVenueReturn(UUID exchangeId) {
    var addressHandled = refundAddressGiven;
    var wait = returns.requestVenueReturn(exchangeId);
    while (wait == null) {
      var handled = addressHandled;
      Workflow.await(() -> (refundAddressGiven && !handled) || hasNewRecoveryOrder());
      addressHandled = refundAddressGiven;
      recoveryOrdersHandled = recoveryOrders;
      wait = returns.requestVenueReturn(exchangeId);
    }
    untilApplied(exchangeId, Exchange.Stage.VENUE_RETURN_FAILED, wait, 0, payoutResults, PayoutSignal::answers,
      number -> returns.venueReturnTimedOut(exchangeId),
      (number, result) -> returns.applyVenueReturn(exchangeId, result) == PayoutOutcome.COMPLETED ? true : null);
  }

  private void postVenueReturn(UUID exchangeId) {
    var postingWait = returns.requestVenueReturnPosting(exchangeId);
    Predicate<PostingSignal> answers = posted -> posted.answers(postingWait.reference());
    if (Workflow.await(postingWait.timeout(), () -> first(postingResults, answers).isPresent())) {
      returns.applyVenueReturnPosting(exchangeId, first(postingResults, answers).orElseThrow().outcome());
    } else {
      returns.venueReturnPostingTimedOut(exchangeId);
      Async.procedure(() -> applyVenueReturnPostingWhenItArrives(exchangeId, answers));
    }
  }

  private void applyVenueReturnPostingWhenItArrives(UUID exchangeId, Predicate<PostingSignal> answers) {
    Workflow.await(() -> first(postingResults, answers).isPresent());
    returns.applyVenueReturnPosting(exchangeId, first(postingResults, answers).orElseThrow().outcome());
  }

  private interface Applier<T, R> {

    @Nullable
    R apply(int number, T result);
  }

  private record StepEnd<R>(@Nullable R value, int number, @Nullable RecoveryKind end) {

    boolean returned() {
      return end == RecoveryKind.RETURN;
    }
  }

  private <T, R> StepEnd<R> untilApplied(UUID exchangeId, Exchange.Stage stop, ResultWait firstWait, int firstNumber,
    List<T> results, BiPredicate<T, String> answersTo, IntConsumer onTimeout, Applier<T, R> applier) {
    return untilApplied(exchangeId, stop, firstWait, firstNumber, false, results, answersTo, onTimeout, applier);
  }

  private <T, R> StepEnd<R> untilApplied(UUID exchangeId, Exchange.Stage stop, ResultWait firstWait, int firstNumber,
    boolean alreadyTimedOut, List<T> results, BiPredicate<T, String> answersTo, IntConsumer onTimeout,
    Applier<T, R> applier) {
    var wait = firstWait;
    var number = firstNumber;
    var timedOut = alreadyTimedOut;
    while (true) {
      var reference = wait.reference();
      Predicate<T> answers = result -> answersTo.test(result, reference);
      if (!timedOut && !Workflow.await(wait.timeout(), () -> first(results, answers).isPresent())) {
        onTimeout.accept(number);
        timedOut = true;
      }
      if (timedOut) {
        Workflow.await(() -> first(results, answers).isPresent() || hasNewRecoveryOrder());
      }
      var result = first(results, answers);
      Recovery next;
      if (result.isPresent()) {
        var applied = applier.apply(number, result.get());
        if (applied != null) {
          return new StepEnd<>(applied, number, null);
        }
        next = awaitRecovery(exchangeId, stop);
      } else {
        recoveryOrdersHandled++;
        next = recovery.carryOut(exchangeId, stop);
        if (next.kind() == RecoveryKind.NONE) {
          continue;
        }
      }
      if (next.kind() != RecoveryKind.RETRIED) {
        return new StepEnd<>(null, number, next.kind());
      }
      wait = Objects.requireNonNull(next.resultWait());
      number = next.number() == 0 ? number : next.number();
      timedOut = false;
    }
  }

  private Recovery awaitRecovery(UUID exchangeId, Exchange.Stage stop) {
    while (true) {
      Workflow.await(this::hasNewRecoveryOrder);
      recoveryOrdersHandled++;
      var next = recovery.carryOut(exchangeId, stop);
      if (next.kind() != RecoveryKind.NONE) {
        return next;
      }
    }
  }

  private boolean hasNewRecoveryOrder() {
    return recoveryOrders > recoveryOrdersHandled;
  }

  @Override
  public void depositSeen(DepositSignal deposit) {
    reports.addLast(deposit);
  }

  @Override
  public void depositDropped(DepositDroppedSignal drop) {
    reports.addLast(drop);
  }

  @Override
  public void depositPosted(PostingSignal result) {
    postingResults.add(result);
  }

  @Override
  public void depositScreened(ScreeningSignal result) {
    screeningResults.add(result);
  }

  @Override
  public void addressScreened(AddressScreeningSignal result) {
    addressScreenings.add(result);
  }

  @Override
  public void transferSettled(TransferSignal result) {
    transferResults.add(result);
  }

  @Override
  public void venueCredited(CreditSignal result) {
    credits.add(result);
  }

  @Override
  public void venueOrderSettled(VenueOrderSignal result) {
    venueOrderResults.add(result);
  }

  @Override
  public void refundAddressGiven() {
    refundAddressGiven = true;
    refundAddresses++;
  }

  @Override
  public void approvalAnswered() {
    approvalAnswered = true;
  }

  @Override
  public void reviewDecided() {
    reviewDecided = true;
  }

  @Override
  public void recoveryOrdered() {
    recoveryOrders++;
  }

  @Override
  public void payoutSettled(PayoutSignal result) {
    payoutResults.add(result);
  }

  @Override
  public void shortfallSettled(ShortfallSignal result) {
    shortfallResults.add(result);
  }

  private DepositProgress applyDrop(UUID exchangeId, DepositDroppedSignal drop, DepositProgress progress) {
    droppedTransfers.add(drop.transferId());
    var recordedAndNotYetDropped = recordedTransfers.remove(drop.transferId());
    if (!recordedAndNotYetDropped) {
      return progress;
    }
    return activities.dropDeposit(exchangeId, drop.transferId());
  }

  private void applyAgainOtherTransfersSeen() {
    var again = latestSeen.values().stream()
      .filter(report -> !wasDropped(report.transferId()))
      .toList();
    for (var report : again.reversed()) {
      reports.addFirst(report);
    }
  }

  private void keepOtherTransfersSeen(@Nullable String depositTransferId) {
    latestSeen.keySet().stream()
      .filter(transferId -> keepsTheAddress(transferId, depositTransferId))
      .forEach(transfersKeepingTheAddress::add);
  }

  private boolean keepsTheAddress(String transferId, @Nullable String depositTransferId) {
    return !transferId.equals(depositTransferId) && !wasDropped(transferId);
  }

  private boolean wasDropped(String transferId) {
    return droppedTransfers.contains(transferId);
  }

  private static boolean isStale(DepositSignal deposit, @Nullable DepositSignal applied) {
    return applied != null && deposit.isNoNewerThan(applied);
  }

  private void followReportsOnceTheDepositWaitEnded(UUID exchangeId, @Nullable String depositTransferId) {
    while (true) {
      Workflow.await(() -> !reports.isEmpty());
      switch (reports.removeFirst()) {
        case DepositDroppedSignal drop -> {
          transfersKeepingTheAddress.remove(drop.transferId());
          applyDrop(exchangeId, drop, DepositProgress.CONFIRMED);
        }
        case DepositSignal deposit -> {
          var transferId = deposit.transferId();
          if (keepsTheAddress(transferId, depositTransferId)) {
            transfersKeepingTheAddress.add(transferId);
          }
        }
      }
    }
  }

  private void recordReportsOnceTheDepositIsConfirmed(UUID exchangeId, String depositTransferId) {
    while (true) {
      Workflow.await(() -> !reports.isEmpty());
      switch (reports.getFirst()) {
        case DepositDroppedSignal drop -> {
          transfersKeepingTheAddress.remove(drop.transferId());
          applyDrop(exchangeId, drop, DepositProgress.CONFIRMED);
        }
        case DepositSignal deposit -> {
          var transferId = deposit.transferId();
          if (keepsTheAddress(transferId, depositTransferId)
            && activities.recordLaterDeposit(exchangeId, deposit).keepsTheAddress()) {
            transfersKeepingTheAddress.add(transferId);
          }
        }
      }
      reports.removeFirst();
    }
  }

  private void post(UUID exchangeId) {
    var wait = posting.requestPosting(exchangeId);
    untilApplied(exchangeId, Exchange.Stage.DEPOSIT_POSTING_FAILED, wait, 0, postingResults, PostingSignal::answers,
      number -> posting.postingTimedOut(exchangeId),
      (number, result) -> {
        posting.applyPosting(exchangeId, result.reference(), result.outcome());
        return result.outcome() == PostingOutcome.POSTED ? true : null;
      });
  }

  private ScreeningDecision screen(UUID exchangeId) {
    var wait = screening.requestScreening(exchangeId);
    return Objects.requireNonNull(untilApplied(exchangeId, Exchange.Stage.DEPOSIT_SCREENING_FAILED, wait, 0,
      screeningResults, ScreeningSignal::answers, number -> screening.screeningTimedOut(exchangeId),
      (number, result) -> {
        screening.applyScreening(exchangeId, result.decision());
        return result.decision();
      }).value());
  }

  private @Nullable AmountCheckResult checkAmountReceived(UUID exchangeId) {
    try {
      return sweepRequest.checkAmountReceived(exchangeId);
    } catch (ActivityFailure failure) {
      var sweepWaitFromAnEarlierAttempt = sweep.sweepUnrequested(exchangeId, causeOf(failure));
      return sweepWaitFromAnEarlierAttempt == null ? null : AmountCheckResult.of(AmountCheck.WITHIN_LIMITS);
    }
  }

  private ApprovalAnswer awaitApproval(UUID exchangeId, Instant deadline) {
    var untilDeadline = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), deadline);
    if (untilDeadline.isPositive()) {
      Workflow.await(untilDeadline, () -> approvalAnswered);
    }
    return approvals.closeApproval(exchangeId);
  }

  private enum RefundEnd {
    POSTED, HOLDING_DONE, STOPPED
  }

  private enum SendEnd {
    SENT, STOPPED, RESTART
  }

  private RefundEnd refund(UUID exchangeId, RefundReason reason) {
    var wait = requestRefund(exchangeId, reason);
    while (wait == null) {
      var dueAt = refunds.holdingMoveDueAt(exchangeId);
      if (dueAt != null) {
        var untilDue = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), dueAt);
        var claimedBeforeHoldingMove = untilDue.isPositive()
          ? Workflow.await(untilDue, () -> refundAddressGiven)
          : refundAddressGiven;
        if (!claimedBeforeHoldingMove) {
          return holdUnclaimed(exchangeId, reason);
        }
        return sendRefund(exchangeId, reason);
      }
      if (recovery.stopOf(exchangeId) != Exchange.Stage.REFUND_FAILED) {
        return RefundEnd.STOPPED;
      }
      var next = awaitRecovery(exchangeId, Exchange.Stage.REFUND_FAILED);
      wait = next.kind() == RecoveryKind.RETRIED ? next.resultWait() : requestRefund(exchangeId, reason);
    }
    return switch (refundSent(exchangeId, wait)) {
      case SENT -> RefundEnd.POSTED;
      case STOPPED -> RefundEnd.STOPPED;
      case RESTART -> sendRefund(exchangeId, reason);
    };
  }

  private RefundEnd sendRefund(UUID exchangeId, RefundReason reason) {
    while (true) {
      var wait = requestRefund(exchangeId, reason);
      while (wait == null) {
        if (recovery.stopOf(exchangeId) != Exchange.Stage.REFUND_FAILED) {
          return RefundEnd.STOPPED;
        }
        var next = awaitRecovery(exchangeId, Exchange.Stage.REFUND_FAILED);
        wait = next.kind() == RecoveryKind.RETRIED ? next.resultWait() : requestRefund(exchangeId, reason);
      }
      var sent = refundSent(exchangeId, wait);
      if (sent != SendEnd.RESTART) {
        return sent == SendEnd.SENT ? RefundEnd.POSTED : RefundEnd.STOPPED;
      }
    }
  }

  private RefundEnd holdUnclaimed(UUID exchangeId, RefundReason reason) {
    var addressesHandled = refundAddresses;
    var start = requestMove(exchangeId);
    @Nullable
    ResultWait moveWait = null;
    var timedOut = false;
    while (true) {
      if (start != null) {
        switch (start.kind()) {
          case ADDRESS_ON_FILE -> {
            return sendRefund(exchangeId, reason);
          }
          case NOTHING_TO_MOVE -> {
            coolDown(exchangeId);
            return RefundEnd.HOLDING_DONE;
          }
          case MOVE_REQUESTED -> {
            moveWait = Objects.requireNonNull(start.resultWait());
            timedOut = false;
          }
          case STOPPED -> {
            if (recovery.stopOf(exchangeId) != Exchange.Stage.HOLDING_MOVE_FAILED) {
              return RefundEnd.STOPPED;
            }
          }
        }
        start = null;
      }
      if (moveWait != null) {
        var reference = moveWait.reference();
        Predicate<TransferSignal> answers = signal -> signal.answers(reference);
        if (!timedOut && !Workflow.await(moveWait.timeout(), () -> first(transferResults, answers).isPresent())) {
          holding.moveTimedOut(exchangeId);
          timedOut = true;
        }
        if (timedOut) {
          Workflow.await(() -> first(transferResults, answers).isPresent() || hasNewRecoveryOrder());
        }
        var result = first(transferResults, answers);
        if (result.isPresent()) {
          if (holding.applyMove(exchangeId, result.get())) {
            postHolding(exchangeId);
            return awaitClaim(exchangeId, reason);
          }
          moveWait = null;
          continue;
        }
      } else {
        var handled = addressesHandled;
        Workflow.await(() -> hasNewRecoveryOrder() || refundAddresses > handled);
        if (!hasNewRecoveryOrder()) {
          addressesHandled = refundAddresses;
          return sendRefund(exchangeId, reason);
        }
      }
      recoveryOrdersHandled++;
      var next = recovery.carryOut(exchangeId, Exchange.Stage.HOLDING_MOVE_FAILED);
      switch (next.kind()) {
        case RETRIED -> {
          moveWait = Objects.requireNonNull(next.resultWait());
          timedOut = false;
        }
        case RESTART -> start = requestMove(exchangeId);
        default -> {
        }
      }
    }
  }

  private void postHolding(UUID exchangeId) {
    var postingWait = holdingPosting.requestHoldingPosting(exchangeId);
    Predicate<PostingSignal> answers = posted -> posted.answers(postingWait.reference());
    if (Workflow.await(postingWait.timeout(), () -> first(postingResults, answers).isPresent())) {
      holdingPosting.applyHoldingPosting(exchangeId, first(postingResults, answers).orElseThrow().outcome());
    } else {
      holdingPosting.holdingPostingTimedOut(exchangeId);
      Async.procedure(() -> applyHoldingPostingWhenItArrives(exchangeId, answers));
    }
  }

  private void applyHoldingPostingWhenItArrives(UUID exchangeId, Predicate<PostingSignal> answers) {
    Workflow.await(() -> first(postingResults, answers).isPresent());
    holdingPosting.applyHoldingPosting(exchangeId, first(postingResults, answers).orElseThrow().outcome());
  }

  private RefundEnd awaitClaim(UUID exchangeId, RefundReason reason) {
    var endsAt = cooldown.startCooldown(exchangeId);
    Promise<Void> cooled = Async.procedure(() -> keepOrRelease(exchangeId, endsAt));
    Workflow.await(() -> refundAddressGiven);
    sendRefund(exchangeId, reason);
    cooled.get();
    return RefundEnd.HOLDING_DONE;
  }

  private HoldingMoveStart requestMove(UUID exchangeId) {
    try {
      return holdingRequest.requestMove(exchangeId);
    } catch (ActivityFailure failure) {
      return holding.moveUnrequested(exchangeId, causeOf(failure));
    }
  }

  private SendEnd refundSent(UUID exchangeId, ResultWait refundWait) {
    var sent = untilApplied(exchangeId, Exchange.Stage.REFUND_FAILED, refundWait, 0, transferResults,
      TransferSignal::answers, number -> refunds.refundTimedOut(exchangeId),
      (number, result) -> {
        refunds.applyRefund(exchangeId, result);
        return result.outcome() == TransferOutcome.COMPLETED ? true : null;
      });
    if (sent.end() != null) {
      return sent.end() == RecoveryKind.RESTART ? SendEnd.RESTART : SendEnd.STOPPED;
    }
    var postingWait = refundPosting.requestRefundPosting(exchangeId);
    Predicate<PostingSignal> answers = posted -> posted.answers(postingWait.reference());
    if (Workflow.await(postingWait.timeout(), () -> first(postingResults, answers).isPresent())) {
      var outcome = first(postingResults, answers).orElseThrow().outcome();
      refundPosting.applyRefundPosting(exchangeId, postingWait.reference(), outcome);
      if (outcome != PostingOutcome.POSTED) {
        pendingPostings.add(Async.procedure(() -> postRefundOnceOrdered(exchangeId)));
      }
    } else {
      refundPosting.refundPostingTimedOut(exchangeId);
      pendingPostings.add(Async.procedure(() -> postRefund(exchangeId, postingWait, true)));
    }
    return SendEnd.SENT;
  }

  private void postRefundOnceOrdered(UUID exchangeId) {
    var next = awaitRecovery(exchangeId, Exchange.Stage.REFUND_POSTING_FAILED);
    if (next.kind() == RecoveryKind.RETRIED) {
      postRefund(exchangeId, Objects.requireNonNull(next.resultWait()), false);
    }
  }

  private void postRefund(UUID exchangeId, ResultWait wait, boolean timedOut) {
    untilApplied(exchangeId, Exchange.Stage.REFUND_POSTING_FAILED, wait, 0, timedOut, postingResults,
      PostingSignal::answers, number -> refundPosting.refundPostingTimedOut(exchangeId),
      (number, result) -> {
        refundPosting.applyRefundPosting(exchangeId, result.reference(), result.outcome());
        return result.outcome() == PostingOutcome.POSTED ? true : null;
      });
  }

  private @Nullable ResultWait requestRefund(UUID exchangeId, RefundReason reason) {
    if (screensRefunds == null) {
      screensRefunds = Workflow.getVersion(REFUND_SCREENING, Workflow.DEFAULT_VERSION,
        SCREENS_REFUNDS) == SCREENS_REFUNDS;
    }
    if (screensRefunds) {
      return screenAndRequestRefund(exchangeId, reason);
    }
    try {
      return refundRequest.requestRefund(exchangeId, reason);
    } catch (ActivityFailure failure) {
      return refunds.refundUnrequested(exchangeId, reason, causeOf(failure));
    }
  }

  private @Nullable ResultWait screenAndRequestRefund(UUID exchangeId, RefundReason reason) {
    return screenAndSend(exchangeId, reason);
  }

  private @Nullable ResultWait screenAndSend(UUID exchangeId, @Nullable RefundReason reason) {
    var addressesHandled = refundAddresses;
    @Nullable
    RefundScreeningStart start = startScreening(exchangeId, reason);
    @Nullable
    ResultWait screeningWait = null;
    var timedOut = false;
    while (true) {
      if (start != null) {
        switch (start.kind()) {
          case REFUND_REQUESTED -> {
            return start.resultWait();
          }
          case NONE -> {
            return null;
          }
          case SCREENING -> {
            screeningWait = Objects.requireNonNull(start.resultWait());
            timedOut = false;
          }
        }
        start = null;
      }
      var handled = addressesHandled;
      var wait = screeningWait;
      Optional<AddressScreeningSignal> decision = Optional.empty();
      if (wait != null) {
        Predicate<AddressScreeningSignal> answers = screened -> screened.answers(wait.reference());
        Supplier<Boolean> moved = () -> first(addressScreenings, answers).isPresent() || hasNewRecoveryOrder()
          || refundAddresses > handled;
        if (!timedOut && !Workflow.await(wait.timeout(), moved)) {
          refundScreening.refundScreeningTimedOut(exchangeId, wait.reference());
          timedOut = true;
        }
        if (timedOut) {
          Workflow.await(moved);
        }
        decision = first(addressScreenings, answers);
      } else {
        Workflow.await(() -> hasNewRecoveryOrder() || refundAddresses > handled);
      }
      if (decision.isPresent()) {
        var reference = Objects.requireNonNull(wait).reference();
        RefundScreeningEnd end;
        if (reason == null) {
          end = refundScreening.applyRefundScreening(exchangeId, reference, decision.get().decision());
        } else {
          try {
            end = refundScreeningDecision.applyRefundScreening(exchangeId, reference, decision.get().decision());
          } catch (ActivityFailure failure) {
            return refunds.refundUnrequested(exchangeId, reason, causeOf(failure));
          }
        }
        switch (end.kind()) {
          case REFUND_REQUESTED -> {
            return end.resultWait();
          }
          case UNAVAILABLE -> {
            return null;
          }
          case STOPPED, IGNORED -> screeningWait = null;
        }
        continue;
      }
      if (refundAddresses > handled) {
        addressesHandled = refundAddresses;
        start = startScreening(exchangeId, reason);
        continue;
      }
      recoveryOrdersHandled++;
      var next = recovery.carryOut(exchangeId, Exchange.Stage.REFUND_SCREENING_FAILED);
      switch (next.kind()) {
        case RETRIED -> {
          screeningWait = Objects.requireNonNull(next.resultWait());
          timedOut = false;
        }
        case NONE -> {
        }
        default -> {
          return null;
        }
      }
    }
  }

  private RefundScreeningStart startScreening(UUID exchangeId, @Nullable RefundReason reason) {
    return reason == null
      ? refundScreening.requestVenueReturnScreening(exchangeId)
      : refundScreening.requestRefundScreening(exchangeId, reason);
  }

  private static String causeOf(ActivityFailure failure) {
    var cause = failure.getCause() == null ? failure.getMessage() : failure.getCause().getMessage();
    return String.valueOf(cause);
  }

  private @Nullable ResultWait requestSweep(UUID exchangeId) {
    try {
      return sweepRequest.requestSweep(exchangeId);
    } catch (ActivityFailure failure) {
      return sweep.sweepUnrequested(exchangeId, causeOf(failure));
    }
  }

  private void awaitVenueCredit(UUID exchangeId) {
    var wait = venueCredit.requestVenueCredit(exchangeId);
    untilApplied(exchangeId, Exchange.Stage.VENUE_CREDIT_FAILED, wait, 0, credits, CreditSignal::answers,
      number -> venueCredit.venueCreditTimedOut(exchangeId),
      (number, result) -> {
        venueCredit.applyVenueCredit(exchangeId);
        return true;
      });
  }

  private void postSweep(UUID exchangeId) {
    var wait = sweepPosting.requestSweepPosting(exchangeId);
    untilApplied(exchangeId, Exchange.Stage.SWEEP_POSTING_FAILED, wait, 0, postingResults, PostingSignal::answers,
      number -> sweepPosting.sweepPostingTimedOut(exchangeId),
      (number, result) -> {
        sweepPosting.applySweepPosting(exchangeId, result.reference(), result.outcome());
        return result.outcome() == PostingOutcome.POSTED ? true : null;
      });
  }

  private static <T> T await(ResultWait wait, List<T> results, Predicate<T> answers, Runnable onTimeout) {
    if (!Workflow.await(wait.timeout(), () -> first(results, answers).isPresent())) {
      onTimeout.run();
      Workflow.await(() -> first(results, answers).isPresent());
    }
    return first(results, answers).orElseThrow();
  }

  private static <T> Optional<T> first(List<T> results, Predicate<T> answers) {
    return results.stream().filter(answers).findFirst();
  }

  private boolean awaitReportUntil(Instant deadline) {
    var untilDeadline = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), deadline);
    if (untilDeadline.isPositive()) {
      Workflow.await(untilDeadline, () -> !reports.isEmpty());
    }
    return !reports.isEmpty();
  }
}
