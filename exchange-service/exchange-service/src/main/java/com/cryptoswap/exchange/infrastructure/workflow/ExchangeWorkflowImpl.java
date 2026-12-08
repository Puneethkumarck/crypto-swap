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

// The Exchange is created in Waiting. The Workflow waits for a deposit or the deposit deadline, whichever comes first.
// At the deadline an Activity expires the Exchange and answers when its late-deposit window ends; the Workflow then
// waits for a deposit until then, and if none comes, the Exchange stays Expired and the cooldown below starts. Once a
// deposit is recorded the deadlines no longer apply, and it waits until the deposit has its confirmations. Signals
// received while the expiry runs stay queued and are applied after it. Deposit signals are applied one at a time, in
// the order received, each through an Activity, and a redelivered or stale one is skipped. The confirmed deposit is
// then recorded in the Ledger, and once recorded, screened. A deposit screening lets proceed is swept to the Venue, the
// Venue's credit of it is waited for, and the sweep is recorded in the Ledger (ADR-0002); the amount swept is then
// converted with Venue Orders, each recorded in the Ledger, until nothing is left that can sell (#26), and the proceeds
// are paid out to the Recipient Address and the payout recorded in the Ledger (#28). Each is a request and a wait
// (ADR-0024): an Activity requests it, and the Workflow waits for the result under that request's reference, for at
// most the timeout the Activity returns. Past it, an Activity stops the Exchange for an operator and the wait goes on,
// so a late result is still applied. The first result for the reference is applied, once; any other is ignored. A
// refused Posting or a failed sweep leaves the Exchange for an operator and the Workflow goes no further, as does a
// sweep that could not be requested because the Venue's funding address could not be read. Before the sweep, the amount
// received is checked against the pair's limits, read fresh (#30), and within them, the fresh Estimate against the
// original (#32): one worse beyond the threshold waits in Awaiting Approval for the Guest's answer signal until its
// deadline, a durable timer; an approval goes on to the sweep, and a decline or no answer by then refunds the deposit,
// which reads Refund Pending while in flight. A deposit outside the limits is refunded to the Refund Address instead,
// the refund waited for and recorded in the Ledger, and a refund that could not be requested, failed, or was not made
// (nothing to refund) leaves the Exchange where it stopped; with no Refund Address the Workflow waits in Refund Pending
// until the Guest gives one (#31), for the holding-move delay; past it the deposit moves to the holding wallet, its
// Deposit Address cools down, and the Workflow keeps waiting for the Guest's claim, refunded from there (#34). A limits
// read that failed for good stops the Exchange as an unrequested sweep does.
// Once the payout's or the refund's Posting result is applied, or an Expired Exchange's late-deposit window ends, the
// Exchange is finished with its Deposit Address (#33): it keeps the address through a cooldown, a durable timer, and
// then asks custody-service to release it with no result to wait for (ADR-0029), unless a transfer other than the
// deposit, reported once the wait for a deposit ended, keeps it for an operator. Workflow code is deterministic and
// takes its time from Temporal (ADR-0011, ADR-0024).
//
// custody-service can drop a deposit it reported (#76). Deposit and drop signals share one queue, in the order
// received, and a dropped transfer is remembered, so a report of it that arrives after its drop (the two topics are
// not ordered with each other) is never recorded. A drop of a recorded transfer runs an Activity: while the deposit
// gains confirmations the Exchange returns to Waiting, its deadlines apply again from the start, and the latest
// report of every other transfer seen meanwhile (a replacement) is applied again. Once the deposit is confirmed,
// a drop received while the Workflow still runs goes to the same Activity, which alerts an operator, and a report of
// another transfer is remembered for the cooldown.
public class ExchangeWorkflowImpl implements ExchangeWorkflow {

  // Every Activity is idempotent, so it is retried until it succeeds, at most a minute apart; all but the sweep's
  // request, below.
  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
    .setStartToCloseTimeout(Duration.ofSeconds(30))
    .setRetryOptions(RetryOptions.newBuilder()
      .setInitialInterval(Duration.ofSeconds(1))
      .setMaximumInterval(Duration.ofMinutes(1))
      .build())
    .build();
  // The sweep's request reads the Venue's funding address from venue-service before any Stage changes, so it has no
  // result wait and no timeout of its own (ADR-0024). A refusal or an answer that is not a funding address for the
  // Asset is not retried (ADR-0019); any other failure is tried at most ten times, about five minutes with the
  // backoff above. Past that, the Exchange stops for an operator.
  static final int SWEEP_REQUEST_ATTEMPTS = 10;
  private static final ActivityOptions SWEEP_REQUEST = ActivityOptions.newBuilder(ACTIVITY)
    .setRetryOptions(RetryOptions.newBuilder(ACTIVITY.getRetryOptions())
      .setMaximumAttempts(SWEEP_REQUEST_ATTEMPTS)
      .setDoNotRetry(VenueServiceClientException.class.getName(), VenueServiceResponseException.class.getName())
      .build())
    .build();
  // The refund's request reads custody-service's network fee estimate for BTC and ETH before any Stage changes, under
  // the same terms (ADR-0024, #30): a refusal or an answer that cannot be used is not retried; any other failure is
  // tried at most ten times. Past that, the Exchange stops for an operator.
  static final int REFUND_REQUEST_ATTEMPTS = 10;
  private static final ActivityOptions REFUND_REQUEST = ActivityOptions.newBuilder(ACTIVITY)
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
  private final RefundActivities refundRequest = Workflow.newActivityStub(RefundActivities.class, REFUND_REQUEST);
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
  // The move's request reads the fee estimate as the refund's does, under the same terms (ADR-0024, #34).
  private final HoldingActivities holdingRequest = Workflow.newActivityStub(HoldingActivities.class, REFUND_REQUEST);
  private final HoldingPostingActivities holdingPosting = Workflow.newActivityStub(HoldingPostingActivities.class,
    ACTIVITY);
  private final Deque<DepositReport> reports = new ArrayDeque<>();
  // The latest report of each transfer seen, in the order first seen, to apply again after a drop.
  private final Map<String, DepositSignal> latestSeen = new LinkedHashMap<>();
  private final Set<String> droppedTransfers = new HashSet<>();
  // Transfers handed to the Activity that records a deposit and not dropped since.
  private final Set<String> recordedTransfers = new HashSet<>();
  // Transfers other than the Exchange's deposit reported once the wait for a deposit ended, and not dropped since, in
  // the order first seen; the first keeps the Deposit Address (#33).
  private final SequencedSet<String> laterTransfers = new LinkedHashSet<>();
  private final List<PostingSignal> postingResults = new ArrayList<>();
  private final List<ScreeningSignal> screeningResults = new ArrayList<>();
  private final List<TransferSignal> transferResults = new ArrayList<>();
  private final List<CreditSignal> credits = new ArrayList<>();
  private final List<VenueOrderSignal> venueOrderResults = new ArrayList<>();
  private final List<PayoutSignal> payoutResults = new ArrayList<>();
  private boolean refundAddressGiven;
  private boolean approvalAnswered;

  @Override
  public void run(ExchangeWorkflowStart start) {
    var exchangeId = start.exchangeId();
    var progress = DepositProgress.WAITING;
    var deadline = start.depositDeadline();
    var expired = false;
    @Nullable
    DepositSignal applied = null;
    while (progress != DepositProgress.CONFIRMED) {
      if (progress == DepositProgress.WAITING && !awaitDepositUntil(deadline)) {
        if (expired) {
          keepOtherTransfersSeen(null);
          Async.procedure(() -> followReportsOnceTheDepositWaitEnded(exchangeId, null));
          coolDown(exchangeId);
          return;
        }
        deadline = activities.expire(exchangeId);
        expired = true;
        continue;
      }
      Workflow.await(() -> !reports.isEmpty());
      switch (reports.removeFirst()) {
        case DepositDroppedSignal drop -> {
          var before = progress;
          progress = applyDrop(exchangeId, drop, progress);
          if (before != DepositProgress.WAITING && progress == DepositProgress.WAITING) {
            applied = null;
            deadline = start.depositDeadline();
            expired = false;
            applyAgainOtherTransfersSeen();
          }
        }
        case DepositSignal deposit -> {
          latestSeen.merge(deposit.transferId(), deposit,
            (earlier, later) -> later.isNoNewerThan(earlier) ? earlier : later);
          if (droppedTransfers.contains(deposit.transferId())
            || (applied != null && deposit.isNoNewerThan(applied))) {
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
      // TODO(#38): wait for the operator's review of a held deposit.
      return;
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

  // The Exchange is finished with its Deposit Address (#33): an Activity starts the cooldown and answers when it ends,
  // and the Workflow waits on a durable timer until then, or until a transfer other than the deposit is reported. With
  // no such transfer an Activity releases the address, a request that asks for no result (ADR-0029); otherwise the
  // first one keeps the address, recorded for an operator by an Activity. Either way the Workflow then completes.
  private void coolDown(UUID exchangeId) {
    keepOrRelease(exchangeId, cooldown.startCooldown(exchangeId));
  }

  // Waits out the cooldown that ends at the time given, then releases the Deposit Address or keeps it, as above.
  private void keepOrRelease(UUID exchangeId, Instant endsAt) {
    var untilEnd = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), endsAt);
    if (untilEnd.isPositive()) {
      Workflow.await(untilEnd, () -> !laterTransfers.isEmpty());
    }
    // A report that came with the timer is still queued: the procedure that follows reports takes it first.
    Workflow.await(reports::isEmpty);
    if (laterTransfers.isEmpty()) {
      cooldown.releaseAddress(exchangeId);
    } else {
      cooldown.holdAddress(exchangeId, laterTransfers.getFirst());
    }
  }

  // Requests the payout of the converted proceeds (#28), waits for venue-service's result, past the timeout if need be,
  // and applies it. Null when there was nothing to pay out and the Exchange stopped for an operator.
  private @Nullable PayoutOutcome payOut(UUID exchangeId) {
    var wait = payouts.requestPayout(exchangeId);
    if (wait == null) {
      return null;
    }
    var result = await(wait, payoutResults, signal -> signal.answers(wait.reference()),
      () -> payouts.payoutTimedOut(exchangeId));
    return payouts.applyPayout(exchangeId, result);
  }

  // Requests the payout's Posting, waits for ledger-service's result, past the timeout if need be, and applies it. A
  // refused one alerts an operator, and the Workflow ends either way: the Guest has the coins.
  private void postPayout(UUID exchangeId) {
    var wait = payoutPosting.requestPayoutPosting(exchangeId);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> payoutPosting.payoutPostingTimedOut(exchangeId)).outcome();
    payoutPosting.applyPayoutPosting(exchangeId, outcome);
  }

  // Converts the amount swept on the Venue (#26): order 1 sells it, and while an order leaves a tradable remainder, the
  // next sells that, once the order's Posting is recorded, or at once when it had nothing to record. A failed order, a
  // refused Posting or the cap of Venue Orders leaves the Exchange for an operator. Whether conversion ended, with
  // nothing left that can sell.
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

  // Requests Venue Order number n's Posting, waits for ledger-service's result, past the timeout if need be, and
  // applies it.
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
  public void payoutSettled(PayoutSignal result) {
    payoutResults.add(result);
  }

  // Remembers the dropped transfer, and has the Activity apply the drop when a deposit of it was recorded; once
  // applied, a redelivered drop runs nothing. Returns how far the deposit has come.
  private DepositProgress applyDrop(UUID exchangeId, DepositDroppedSignal drop, DepositProgress progress) {
    droppedTransfers.add(drop.transferId());
    if (!recordedTransfers.remove(drop.transferId())) {
      return progress;
    }
    return activities.dropDeposit(exchangeId, drop.transferId());
  }

  // Puts the latest report of every transfer seen and not dropped back at the head of the queue, in the order
  // first seen, so a replacement that arrived while the dropped deposit was gaining confirmations is applied.
  private void applyAgainOtherTransfersSeen() {
    var again = latestSeen.values().stream()
      .filter(report -> !droppedTransfers.contains(report.transferId()))
      .toList();
    for (var report : again.reversed()) {
      reports.addFirst(report);
    }
  }

  // Once the wait for a deposit ended, every transfer seen before, other than the deposit and not dropped, keeps the
  // Deposit Address (#33): a transfer the Exchange did not take, reported while the deposit was confirming or to an
  // Expired Exchange, may not be reported again.
  private void keepOtherTransfersSeen(@Nullable String depositTransferId) {
    latestSeen.keySet().stream()
      .filter(transferId -> !transferId.equals(depositTransferId) && !droppedTransfers.contains(transferId))
      .forEach(laterTransfers::add);
  }

  // Runs beside every step once the wait for a deposit ended, the deposit confirmed or an Expired Exchange's
  // late-deposit window over: each drop of a recorded transfer goes to the Activity, which changes nothing and alerts
  // an operator. A report of a transfer other than the deposit, given here, and not dropped, is remembered so it keeps
  // the Deposit Address (#33), and a later drop of it forgets it. With no deposit every report counts. It records no deposit and makes no Temporal command but the drop's
  // Activity, as the procedure it replaced, so a Workflow that ran that one replays. Ends with the Workflow.
  private void followReportsOnceTheDepositWaitEnded(UUID exchangeId, @Nullable String depositTransferId) {
    while (true) {
      Workflow.await(() -> !reports.isEmpty());
      switch (reports.removeFirst()) {
        case DepositDroppedSignal drop -> {
          laterTransfers.remove(drop.transferId());
          applyDrop(exchangeId, drop, DepositProgress.CONFIRMED);
        }
        case DepositSignal deposit -> {
          var transferId = deposit.transferId();
          if (!transferId.equals(depositTransferId) && !droppedTransfers.contains(transferId)) {
            laterTransfers.add(transferId);
          }
        }
      }
    }
  }

  // Requests the deposit's Posting, waits for ledger-service's result, past the timeout if need be, and applies it.
  private PostingOutcome post(UUID exchangeId) {
    var wait = posting.requestPosting(exchangeId);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> posting.postingTimedOut(exchangeId)).outcome();
    posting.applyPosting(exchangeId, outcome);
    return outcome;
  }

  // Requests the screening, waits for its decision, past the timeout if need be, and applies it.
  private ScreeningDecision screen(UUID exchangeId) {
    var wait = screening.requestScreening(exchangeId);
    var decision = await(wait, screeningResults, result -> result.answers(wait.reference()),
      () -> screening.screeningTimedOut(exchangeId)).decision();
    screening.applyScreening(exchangeId, decision);
    return decision;
  }

  // Requests the sweep, waits for custody-service's result, past the timeout if need be, and applies it. Null when
  // the sweep could not be requested and the Exchange stopped for an operator.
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

  // Checks the amount received against the pair's fresh limits within the sweep request's bound (#30). Once the check
  // has failed for good, the sweep could not be requested: an Activity stops the Exchange for an operator, and null is
  // given. A wait it gives instead, for a sweep an earlier run requested, cannot follow a failed check, so it counts as
  // within the limits.
  private @Nullable AmountCheckResult checkAmountReceived(UUID exchangeId) {
    try {
      return sweepRequest.checkAmountReceived(exchangeId);
    } catch (ActivityFailure failure) {
      var wait = sweep.sweepUnrequested(exchangeId, causeOf(failure));
      return wait == null ? null : AmountCheckResult.of(AmountCheck.WITHIN_LIMITS);
    }
  }

  // Waits in Awaiting Approval for the Guest's answer until the deadline (#32), a durable timer, then has an Activity
  // close it: the answer on file, which may have been saved before its signal arrived, or TIMED_OUT, which it records.
  // A signal that arrives after that is ignored.
  private ApprovalAnswer awaitApproval(UUID exchangeId, Instant deadline) {
    var untilDeadline = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), deadline);
    if (untilDeadline.isPositive()) {
      Workflow.await(untilDeadline, () -> approvalAnswered);
    }
    return approvals.closeApproval(exchangeId);
  }

  // How a refund ended: its Posting result applied, so the Exchange is finished with its Deposit Address and the
  // cooldown is to start; done with the deposit moved to the holding wallet, the cooldown already run (#34); or
  // stopped, for an operator or with nothing to refund.
  private enum RefundEnd {
    POSTED, HOLDING_DONE, STOPPED
  }

  // Refunds the deposit to the Refund Address (#30): requests the refund within its bound, waits for custody-service's
  // result, past the timeout if need be, applies it, and once confirmed records it in the Ledger. With no Refund
  // Address on file the Exchange is in Refund Pending: the Workflow waits for the signal that the Guest gave one (#31),
  // then requests the refund again, until the holding-move delay since it entered Refund Pending, a durable timer. Then
  // the deposit moves to the holding wallet (#34, ADR-0004), as holdUnclaimed says. A refund that could not be
  // requested, or that sent nothing, or that failed, leaves the Exchange for an operator, or where it ends.
  private RefundEnd refund(UUID exchangeId, RefundReason reason) {
    var wait = requestRefund(exchangeId, reason);
    if (wait == null) {
      var dueAt = refunds.holdingMoveDueAt(exchangeId);
      if (dueAt == null) {
        // The operator's retry of an unrequested refund is #40's.
        return RefundEnd.STOPPED;
      }
      var untilDue = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), dueAt);
      var given = untilDue.isPositive() ? Workflow.await(untilDue, () -> refundAddressGiven) : refundAddressGiven;
      if (!given) {
        return holdUnclaimed(exchangeId, reason);
      }
      wait = requestRefund(exchangeId, reason);
    }
    return wait != null && refundSent(exchangeId, wait) ? RefundEnd.POSTED : RefundEnd.STOPPED;
  }

  // The holding-move delay ran out with no Refund Address signalled (#34, ADR-0004). An Activity decides from the
  // record: a Refund Address on file is refunded as on the signal; a deposit too small to move leaves the Exchange
  // Failed and its Deposit Address cools down; otherwise the move to the holding wallet is waited for, past the
  // timeout if need be, and recorded in the Ledger. A move that could not be requested or failed leaves the Exchange
  // for an operator. Once the move's Posting result is applied, the cooldown starts and runs alongside, and the
  // Workflow waits, with no deadline, as the Guest's claim does not expire, for a Refund Address, refunded from the
  // holding wallet, then for the cooldown to end before it completes.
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

  // Waits for the move's result, past the timeout if need be, applies it, and once confirmed asks for its Posting in
  // the Ledger. Whether the move completed; a failed one is left for an operator. The coins are in the holding wallet
  // whatever the Posting's result, so past its timeout the Workflow goes on, and a late result is still applied,
  // alongside.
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
      Async.procedure(() -> {
        Workflow.await(() -> first(postingResults, answers).isPresent());
        holdingPosting.applyHoldingPosting(exchangeId, first(postingResults, answers).orElseThrow().outcome());
      });
    }
    return true;
  }

  // The deposit is in the holding wallet: the cooldown starts, here, so a claim that follows at once cannot take the
  // Exchange past the Stages that start it, and runs alongside. The Workflow waits with no deadline for a Refund
  // Address, refunds from the holding wallet, then waits for the cooldown to end.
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

  // Requests the move within its bound. Once the request has failed for good, an Activity answers what was decided
  // when an earlier attempt decided it after all, and otherwise stops the Exchange for an operator.
  private HoldingMoveStart requestMove(UUID exchangeId) {
    try {
      return holdingRequest.requestMove(exchangeId);
    } catch (ActivityFailure failure) {
      return holding.moveUnrequested(exchangeId, causeOf(failure));
    }
  }

  // Waits for the requested refund's result, past the timeout if need be, applies it, and once confirmed records it in
  // the Ledger. Whether the refund's Posting result was applied.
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

  // Requests the refund within its bound. Once the request has failed for good, an Activity gives the refund's wait
  // when an earlier attempt requested it after all, and otherwise stops the Exchange for an operator and gives null.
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

  // Requests the sweep within its bound. Once the request has failed for good, an Activity gives the sweep's wait when
  // an earlier attempt requested it after all, and otherwise stops the Exchange for an operator and gives null.
  private @Nullable ResultWait requestSweep(UUID exchangeId) {
    try {
      return sweepRequest.requestSweep(exchangeId);
    } catch (ActivityFailure failure) {
      return sweep.sweepUnrequested(exchangeId, causeOf(failure));
    }
  }

  // Asks for the Venue's credit of the sweep, waits for it, past the timeout if need be, and applies it.
  private void awaitVenueCredit(UUID exchangeId) {
    var wait = venueCredit.requestVenueCredit(exchangeId);
    await(wait, credits, signal -> signal.answers(wait.reference()),
      () -> venueCredit.venueCreditTimedOut(exchangeId));
    venueCredit.applyVenueCredit(exchangeId);
  }

  // Requests the sweep's Posting, waits for ledger-service's result, past the timeout if need be, and applies it.
  private PostingOutcome postSweep(UUID exchangeId) {
    var wait = sweepPosting.requestSweepPosting(exchangeId);
    var outcome = await(wait, postingResults, result -> result.answers(wait.reference()),
      () -> sweepPosting.sweepPostingTimedOut(exchangeId)).outcome();
    sweepPosting.applySweepPosting(exchangeId, outcome);
    return outcome;
  }

  // The first result received that answers the request, waited for up to the request's timeout; past it, onTimeout
  // stops the Exchange for an operator and the wait goes on with no end.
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

  // Whether a deposit signal is waiting before the deadline passes; at once when it has passed. A signal received in
  // the Workflow task in which the timer fires counts as before it, so the Exchange is not expired under a deposit
  // it already holds.
  private boolean awaitDepositUntil(Instant deadline) {
    var untilDeadline = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), deadline);
    if (untilDeadline.isPositive()) {
      Workflow.await(untilDeadline, () -> !reports.isEmpty());
    }
    return !reports.isEmpty();
  }
}
