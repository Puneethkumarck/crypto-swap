package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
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
  private final Deque<DepositSignal> deposits = new ArrayDeque<>();
  private final List<PostingSignal> postingResults = new ArrayList<>();
  private final List<ScreeningSignal> screeningResults = new ArrayList<>();

  @Override
  public void run(ExchangeWorkflowStart start) {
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
        deadline = activities.expire(start.exchangeId());
        expired = true;
        continue;
      }
      Workflow.await(() -> !deposits.isEmpty());
      var next = deposits.removeFirst();
      if (applied != null && next.isNoNewerThan(applied)) {
        continue;
      }
      progress = activities.recordDeposit(start.exchangeId(), next);
      applied = next;
    }
    if (post(start.exchangeId()) == PostingOutcome.REFUSED) {
      // TODO(#40): wait for the operator's retry of a refused Posting.
      return;
    }
    screen(start.exchangeId());
    // TODO(#24): sweep a deposit screening let proceed. TODO(#38): wait for the operator's review of a held one.
  }

  @Override
  public void depositSeen(DepositSignal deposit) {
    deposits.addLast(deposit);
  }

  @Override
  public void depositPosted(PostingSignal result) {
    postingResults.add(result);
  }

  @Override
  public void depositScreened(ScreeningSignal result) {
    screeningResults.add(result);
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
      Workflow.await(untilDeadline, () -> !deposits.isEmpty());
    }
    return !deposits.isEmpty();
  }
}
