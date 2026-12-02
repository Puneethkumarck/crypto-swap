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
// first; once a deposit is recorded the deadline no longer applies, and it waits until the deposit has its
// confirmations. Deposit signals are applied one at a time, in the order received, each through an Activity,
// and a redelivered or stale one is skipped. Workflow code is deterministic and takes its time from Temporal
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
    // TODO(#21): screen the confirmed deposit.
  }

  @Override
  public void depositSeen(DepositSignal deposit) {
    deposits.addLast(deposit);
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
