package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import org.jspecify.annotations.Nullable;

// The Exchange is created in Waiting. The Workflow waits for a deposit or the deposit deadline, whichever comes
// first. At the deadline an Activity expires the Exchange and answers when its late-deposit window ends; the
// Workflow then waits for a deposit until then, and completes, the Exchange still Expired, if none comes. Once a
// deposit is recorded the deadlines no longer apply, and it waits until the deposit has its confirmations.
// Signals received while the expiry runs stay queued and are applied after it. Deposit signals are applied one at a
// time, in the order received, each through an Activity, and a redelivered or stale one is skipped. Workflow code is deterministic and takes its time from Temporal
// (ADR-0011, ADR-0024).
public class ExchangeWorkflowImpl implements ExchangeWorkflow {

  // Recording a deposit is idempotent, so it is retried until it succeeds, at most a minute apart.
  private static final ActivityOptions DEPOSIT_ACTIVITY = ActivityOptions.newBuilder()
    .setStartToCloseTimeout(Duration.ofSeconds(30))
    .setRetryOptions(RetryOptions.newBuilder()
      .setInitialInterval(Duration.ofSeconds(1))
      .setMaximumInterval(Duration.ofMinutes(1))
      .build())
    .build();

  private final DepositActivities activities = Workflow.newActivityStub(DepositActivities.class, DEPOSIT_ACTIVITY);
  private final Deque<DepositSignal> deposits = new ArrayDeque<>();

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
    // TODO(#21): screen the confirmed deposit.
  }

  @Override
  public void depositSeen(DepositSignal deposit) {
    deposits.addLast(deposit);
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
