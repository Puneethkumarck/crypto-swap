package com.cryptoswap.exchange.infrastructure.workflow;

import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.time.Instant;

// The Exchange is created in Waiting; the Workflow arms the expiry timer to the deposit deadline.
// Workflow code is deterministic and takes its time from Temporal (ADR-0011, ADR-0024).
public class ExchangeWorkflowImpl implements ExchangeWorkflow {

  @Override
  public void run(ExchangeWorkflowStart start) {
    var now = Instant.ofEpochMilli(Workflow.currentTimeMillis());
    var untilDeadline = Duration.between(now, start.depositDeadline());
    if (untilDeadline.isPositive()) {
      Workflow.sleep(untilDeadline);
    }
    // TODO(#29): move the Exchange to Expired when no deposit has arrived.
  }
}
