package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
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
// first; once a deposit is recorded the deadline no longer applies, and it waits until the deposit has its
// confirmations. Deposit signals are applied one at a time, in the order received, each through an Activity,
// and a redelivered or stale one is skipped. The confirmed deposit is then screened: an Activity requests it, and the
// Workflow waits for the decision under that request's reference, for at most the timeout the Activity returns. Past
// it, an Activity stops the Exchange for an operator and the wait goes on, so a late decision is still applied. The
// first decision for the reference is applied, once; any other is ignored. Workflow code is deterministic and takes
// its time from Temporal (ADR-0011, ADR-0024).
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
  private final ScreeningActivities screening = Workflow.newActivityStub(ScreeningActivities.class, ACTIVITY);
  private final Deque<DepositSignal> deposits = new ArrayDeque<>();
  private final List<ScreeningSignal> screeningResults = new ArrayList<>();

  @Override
  public void run(ExchangeWorkflowStart start) {
    var progress = DepositProgress.WAITING;
    @Nullable
    DepositSignal applied = null;
    while (progress != DepositProgress.CONFIRMED) {
      if (progress == DepositProgress.WAITING && !awaitDepositUntil(start.depositDeadline())) {
        // TODO(#29): move the Exchange to Expired when no deposit has arrived.
        return;
      }
      Workflow.await(() -> !deposits.isEmpty());
      var next = deposits.removeFirst();
      if (applied != null && next.isNoNewerThan(applied)) {
        continue;
      }
      progress = activities.recordDeposit(start.exchangeId(), next);
      applied = next;
    }
    screen(start.exchangeId());
    // TODO(#24): sweep a deposit screening let proceed. TODO(#38): wait for the operator's review of a held one.
  }

  @Override
  public void depositSeen(DepositSignal deposit) {
    deposits.addLast(deposit);
  }

  @Override
  public void depositScreened(ScreeningSignal result) {
    screeningResults.add(result);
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

  // Whether a deposit signal is waiting before the deadline passes; at once when it has passed.
  private boolean awaitDepositUntil(Instant deadline) {
    var untilDeadline = Duration.between(Instant.ofEpochMilli(Workflow.currentTimeMillis()), deadline);
    if (!untilDeadline.isPositive()) {
      return !deposits.isEmpty();
    }
    return Workflow.await(untilDeadline, () -> !deposits.isEmpty());
  }
}
