package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Async;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The Exchange is created in Waiting. The Workflow waits for a deposit or the deposit deadline, whichever comes
// first. At the deadline an Activity expires the Exchange and answers when its late-deposit window ends; the
// Workflow then waits for a deposit until then, and completes, the Exchange still Expired, if none comes. Once a
// deposit is recorded the deadlines no longer apply, and it waits until the deposit has its confirmations.
// Signals received while the expiry runs stay queued and are applied after it. Deposit signals are applied one at a
// time, in the order received, each through an Activity, and a redelivered or stale one is skipped. The confirmed
// deposit is then recorded in the Ledger, and once recorded, screened. Each is a request and a wait (ADR-0024): an
// Activity requests it, and the Workflow waits for the result under that request's reference, for at most the
// timeout the Activity returns. Past it, an Activity stops the Exchange for an operator and the wait goes on, so a
// late result is still applied. The first result for the reference is applied, once; any other is ignored. A refused
// Posting leaves the Exchange for an operator and the deposit is not screened. Workflow code is deterministic and
// takes its time from Temporal (ADR-0011, ADR-0024).
//
// custody-service can drop a deposit it reported (#76). Deposit and drop signals share one queue, in the order
// received, and a dropped transfer is remembered, so a report of it that arrives after its drop (the two topics are
// not ordered with each other) is never recorded. A drop of a recorded transfer runs an Activity: while the deposit
// gains confirmations the Exchange returns to Waiting, its deadlines apply again from the start, and the latest
// report of every other transfer seen meanwhile (a replacement) is applied again. Once the deposit is confirmed,
// a drop received while the Workflow still runs goes to the same Activity, which alerts an operator.
public class ExchangeWorkflowImpl implements ExchangeWorkflow {

  // Every Activity is idempotent, so it is retried until it succeeds, at most a minute apart.
  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
    .setStartToCloseTimeout(Duration.ofSeconds(30))
    .setRetryOptions(RetryOptions.newBuilder()
      .setInitialInterval(Duration.ofSeconds(1))
      .setMaximumInterval(Duration.ofMinutes(1))
      .build())
    .build();

  private final DepositActivities activities = Workflow.newActivityStub(DepositActivities.class, ACTIVITY);
  private final PostingActivities posting = Workflow.newActivityStub(PostingActivities.class, ACTIVITY);
  private final ScreeningActivities screening = Workflow.newActivityStub(ScreeningActivities.class, ACTIVITY);
  private final Deque<DepositReport> reports = new ArrayDeque<>();
  // The latest report of each transfer seen, in the order first seen, to apply again after a drop.
  private final Map<String, DepositSignal> latestSeen = new LinkedHashMap<>();
  private final Set<String> droppedTransfers = new HashSet<>();
  // Transfers handed to the Activity that records a deposit and not dropped since.
  private final Set<String> recordedTransfers = new HashSet<>();
  private final List<PostingSignal> postingResults = new ArrayList<>();
  private final List<ScreeningSignal> screeningResults = new ArrayList<>();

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
          // TODO(#33): start the Deposit Address cooldown when the late-deposit window ends.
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
    Async.procedure(this::applyDropsOnceConfirmed, exchangeId);
    if (post(exchangeId) == PostingOutcome.REFUSED) {
      // TODO(#40): wait for the operator's retry of a refused Posting.
      return;
    }
    screen(exchangeId);
    // TODO(#24): sweep a deposit screening let proceed. TODO(#38): wait for the operator's review of a held one.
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

  // Runs beside the Posting and the screening once the deposit is confirmed: each drop of a recorded transfer goes
  // to the Activity, which changes nothing and alerts an operator. Ends with the Workflow.
  private void applyDropsOnceConfirmed(UUID exchangeId) {
    while (true) {
      Workflow.await(() -> !reports.isEmpty());
      if (reports.removeFirst() instanceof DepositDroppedSignal drop) {
        applyDrop(exchangeId, drop, DepositProgress.CONFIRMED);
      }
    }
  }

  // Requests the deposit's Posting, waits for ledger-service's result, past the timeout if need be, and applies it.
  private PostingOutcome post(UUID exchangeId) {
    var wait = posting.requestPosting(exchangeId);
    var reference = wait.reference();
    if (!Workflow.await(wait.timeout(), () -> postingResultFor(reference).isPresent())) {
      posting.postingTimedOut(exchangeId);
      Workflow.await(() -> postingResultFor(reference).isPresent());
    }
    var outcome = postingResultFor(reference).orElseThrow().outcome();
    posting.applyPosting(exchangeId, outcome);
    return outcome;
  }

  // The first Posting result received for the request with the reference.
  private Optional<PostingSignal> postingResultFor(String reference) {
    return postingResults.stream().filter(result -> result.answers(reference)).findFirst();
  }

  // Requests the screening, waits for its decision, past the timeout if need be, and applies it.
  private void screen(UUID exchangeId) {
    var wait = screening.requestScreening(exchangeId);
    var reference = wait.reference();
    if (!Workflow.await(wait.timeout(), () -> resultFor(reference).isPresent())) {
      screening.screeningTimedOut(exchangeId);
      Workflow.await(() -> resultFor(reference).isPresent());
    }
    screening.applyScreening(exchangeId, resultFor(reference).orElseThrow().decision());
  }

  // The first decision received for the request with the reference.
  private Optional<ScreeningSignal> resultFor(String reference) {
    return screeningResults.stream().filter(result -> result.answers(reference)).findFirst();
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
