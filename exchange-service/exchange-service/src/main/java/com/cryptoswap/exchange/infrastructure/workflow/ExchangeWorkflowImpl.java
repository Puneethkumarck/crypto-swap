package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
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
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public class ExchangeWorkflowImpl implements ExchangeWorkflow {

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
  private final Deque<DepositReport> reports = new ArrayDeque<>();
  private final Map<String, DepositSignal> latestSeen = new LinkedHashMap<>();
  private final Set<String> droppedTransfers = new HashSet<>();
  private final Set<String> recordedTransfers = new HashSet<>();
  private final SequencedSet<String> transfersKeepingTheAddress = new LinkedHashSet<>();
  private final List<PostingSignal> postingResults = new ArrayList<>();
  private final List<ScreeningSignal> screeningResults = new ArrayList<>();
  private final List<TransferSignal> transferResults = new ArrayList<>();
  private final List<CreditSignal> credits = new ArrayList<>();
  private final List<VenueOrderSignal> venueOrderResults = new ArrayList<>();
  private final List<PayoutSignal> payoutResults = new ArrayList<>();
  private boolean refundAddressGiven;
  private boolean approvalAnswered;
  private boolean reviewDecided;

  @Override
  public void run(ExchangeWorkflowStart start) {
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
    keepOtherTransfersSeen(depositTransferId);
    Async.procedure(() -> followReportsOnceTheDepositWaitEnded(exchangeId, depositTransferId));
    if (post(exchangeId) == PostingOutcome.REFUSED) {
      // TODO(#40): wait for the operator's retry of a refused Posting.
      return;
    }
    if (screen(exchangeId) != ScreeningDecision.PROCEED) {
      Workflow.await(() -> reviewDecided);
      if (screening.reviewOutcome(exchangeId) == ReviewOutcome.REFUND) {
        if (refund(exchangeId, RefundReason.REVIEW_REFUSED) == RefundEnd.POSTED) {
          coolDown(exchangeId);
        }
        return;
      }
    }
    var check = checkAmountReceived(exchangeId);
    if (check == null) {
      // TODO(#40): wait for the operator's retry of a check whose limits could not be read.
      return;
    }
    if (check.check() == AmountCheck.OUTSIDE_LIMITS) {
      if (refund(exchangeId, RefundReason.AMOUNT_OUTSIDE_LIMITS) == RefundEnd.POSTED) {
        coolDown(exchangeId);
      }
      return;
    }
    if (check.check() == AmountCheck.DRIFTED) {
      var answer = awaitApproval(exchangeId, Objects.requireNonNull(check.approvalDeadline()));
      if (answer != ApprovalAnswer.APPROVED) {
        var reason = answer == ApprovalAnswer.DECLINED
          ? RefundReason.ESTIMATE_DECLINED
          : RefundReason.APPROVAL_TIMED_OUT;
        if (refund(exchangeId, reason) == RefundEnd.POSTED) {
          coolDown(exchangeId);
        }
        return;
      }
    }
    if (sweep(exchangeId) != TransferOutcome.COMPLETED) {
      // TODO(#40): wait for the operator's retry of a failed or unrequested sweep, or the return of the deposit.
      return;
    }
    awaitVenueCredit(exchangeId);
    if (postSweep(exchangeId) == PostingOutcome.REFUSED) {
      // TODO(#40): wait for the operator's retry of a refused sweep Posting.
      return;
    }
    if (!convert(exchangeId)) {
      return;
    }
    if (payOut(exchangeId) != PayoutOutcome.COMPLETED) {
      // TODO(#40): wait for the operator's retry of a failed or unrequested payout.
      return;
    }
    postPayout(exchangeId);
    coolDown(exchangeId);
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

  private @Nullable PayoutOutcome payOut(UUID exchangeId) {
    var wait = payouts.requestPayout(exchangeId);
    if (wait == null) {
      return null;
    }
    var result = await(wait, payoutResults, signal -> signal.answers(wait.reference()),
      () -> payouts.payoutTimedOut(exchangeId));
    return payouts.applyPayout(exchangeId, result);
  }

  private void postPayout(UUID exchangeId) {
    var wait = payoutPosting.requestPayoutPosting(exchangeId);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> payoutPosting.payoutPostingTimedOut(exchangeId)).outcome();
    payoutPosting.applyPayoutPosting(exchangeId, outcome);
  }

  private boolean convert(UUID exchangeId) {
    for (var number = 1;; number++) {
      var order = number;
      var wait = venueOrders.requestVenueOrder(exchangeId, order);
      if (wait == null) {
        // TODO(#40): wait for the operator once the cap of Venue Orders is reached.
        return false;
      }
      var result = await(wait, venueOrderResults, signal -> signal.answers(wait.reference()),
        () -> venueOrders.venueOrderTimedOut(exchangeId, order));
      var step = venueOrders.applyVenueOrder(exchangeId, order, result);
      if (step == ConversionStep.STOP) {
        // TODO(#40): wait for the operator's retry of a failed Venue Order.
        return false;
      }
      if (step.posts() && postVenueOrder(exchangeId, order) == PostingOutcome.REFUSED) {
        // TODO(#40): wait for the operator's retry of a refused Venue Order Posting.
        return false;
      }
      if (!step.reprices()) {
        return true;
      }
    }
  }

  private PostingOutcome postVenueOrder(UUID exchangeId, int number) {
    var wait = venueOrderPosting.requestVenueOrderPosting(exchangeId, number);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> venueOrderPosting.venueOrderPostingTimedOut(exchangeId, number)).outcome();
    venueOrderPosting.applyVenueOrderPosting(exchangeId, number, outcome);
    return outcome;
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
  public void payoutSettled(PayoutSignal result) {
    payoutResults.add(result);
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

  private PostingOutcome post(UUID exchangeId) {
    var wait = posting.requestPosting(exchangeId);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> posting.postingTimedOut(exchangeId)).outcome();
    posting.applyPosting(exchangeId, outcome);
    return outcome;
  }

  private ScreeningDecision screen(UUID exchangeId) {
    var wait = screening.requestScreening(exchangeId);
    var decision = await(wait, screeningResults, result -> result.answers(wait.reference()),
      () -> screening.screeningTimedOut(exchangeId)).decision();
    screening.applyScreening(exchangeId, decision);
    return decision;
  }

  private @Nullable TransferOutcome sweep(UUID exchangeId) {
    var wait = requestSweep(exchangeId);
    if (wait == null) {
      return null;
    }
    var result = await(wait, transferResults, signal -> signal.answers(wait.reference()),
      () -> sweep.sweepTimedOut(exchangeId));
    sweep.applySweep(exchangeId, result);
    return result.outcome();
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

  private RefundEnd refund(UUID exchangeId, RefundReason reason) {
    var wait = requestRefund(exchangeId, reason);
    if (wait == null) {
      var dueAt = refunds.holdingMoveDueAt(exchangeId);
      if (dueAt == null) {
        return RefundEnd.STOPPED;
      }
      var untilDue = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), dueAt);
      var claimedBeforeHoldingMove = untilDue.isPositive()
        ? Workflow.await(untilDue, () -> refundAddressGiven)
        : refundAddressGiven;
      if (!claimedBeforeHoldingMove) {
        return holdUnclaimed(exchangeId, reason);
      }
      wait = requestRefund(exchangeId, reason);
    }
    return wait != null && refundSent(exchangeId, wait) ? RefundEnd.POSTED : RefundEnd.STOPPED;
  }

  private RefundEnd holdUnclaimed(UUID exchangeId, RefundReason reason) {
    var start = requestMove(exchangeId);
    return switch (start.kind()) {
      case ADDRESS_ON_FILE -> {
        var wait = requestRefund(exchangeId, reason);
        yield wait != null && refundSent(exchangeId, wait) ? RefundEnd.POSTED : RefundEnd.STOPPED;
      }
      case NOTHING_TO_MOVE -> {
        coolDown(exchangeId);
        yield RefundEnd.HOLDING_DONE;
      }
      // TODO(#40): wait for the operator's retry of an unrequested move.
      case STOPPED -> RefundEnd.STOPPED;
      case MOVE_REQUESTED -> moved(exchangeId, Objects.requireNonNull(start.resultWait()))
        ? awaitClaim(exchangeId, reason)
        : RefundEnd.STOPPED;
    };
  }

  private boolean moved(UUID exchangeId, ResultWait moveWait) {
    var result = await(moveWait, transferResults, signal -> signal.answers(moveWait.reference()),
      () -> holding.moveTimedOut(exchangeId));
    if (!holding.applyMove(exchangeId, result)) {
      // TODO(#40): wait for the operator's retry of a failed move.
      return false;
    }
    var postingWait = holdingPosting.requestHoldingPosting(exchangeId);
    Predicate<PostingSignal> answers = posted -> posted.answers(postingWait.reference());
    if (Workflow.await(postingWait.timeout(), () -> first(postingResults, answers).isPresent())) {
      holdingPosting.applyHoldingPosting(exchangeId, first(postingResults, answers).orElseThrow().outcome());
    } else {
      holdingPosting.holdingPostingTimedOut(exchangeId);
      Async.procedure(() -> applyHoldingPostingWhenItArrives(exchangeId, answers));
    }
    return true;
  }

  private void applyHoldingPostingWhenItArrives(UUID exchangeId, Predicate<PostingSignal> answers) {
    Workflow.await(() -> first(postingResults, answers).isPresent());
    holdingPosting.applyHoldingPosting(exchangeId, first(postingResults, answers).orElseThrow().outcome());
  }

  private RefundEnd awaitClaim(UUID exchangeId, RefundReason reason) {
    var endsAt = cooldown.startCooldown(exchangeId);
    Promise<Void> cooled = Async.procedure(() -> keepOrRelease(exchangeId, endsAt));
    Workflow.await(() -> refundAddressGiven);
    var wait = requestRefund(exchangeId, reason);
    if (wait != null) {
      refundSent(exchangeId, wait);
    }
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

  private boolean refundSent(UUID exchangeId, ResultWait refundWait) {
    var result = await(refundWait, transferResults, signal -> signal.answers(refundWait.reference()),
      () -> refunds.refundTimedOut(exchangeId));
    refunds.applyRefund(exchangeId, result);
    if (result.outcome() != TransferOutcome.COMPLETED) {
      // TODO(#40): wait for the operator's retry of a failed refund.
      return false;
    }
    var postingWait = refundPosting.requestRefundPosting(exchangeId);
    var outcome = await(postingWait, postingResults, posted -> posted.answers(postingWait.reference()),
      () -> refundPosting.refundPostingTimedOut(exchangeId)).outcome();
    refundPosting.applyRefundPosting(exchangeId, outcome);
    return true;
  }

  private @Nullable ResultWait requestRefund(UUID exchangeId, RefundReason reason) {
    try {
      return refundRequest.requestRefund(exchangeId, reason);
    } catch (ActivityFailure failure) {
      return refunds.refundUnrequested(exchangeId, reason, causeOf(failure));
    }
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
    await(wait, credits, signal -> signal.answers(wait.reference()),
      () -> venueCredit.venueCreditTimedOut(exchangeId));
    venueCredit.applyVenueCredit(exchangeId);
  }

  private PostingOutcome postSweep(UUID exchangeId) {
    var wait = sweepPosting.requestSweepPosting(exchangeId);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> sweepPosting.sweepPostingTimedOut(exchangeId)).outcome();
    sweepPosting.applySweepPosting(exchangeId, outcome);
    return outcome;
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
