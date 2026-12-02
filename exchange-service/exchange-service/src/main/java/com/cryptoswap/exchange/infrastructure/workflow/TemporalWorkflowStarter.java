package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.application.config.TemporalProperties;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// Starts an Exchange's Workflow under its Exchange ID (ADR-0005). A Workflow with that ID that was
// ever started, running or closed, counts as started: the outbox relays a start at least once, and a
// closed Exchange must not start again.
@Slf4j
@Component
public class TemporalWorkflowStarter {

  private final WorkflowClient client;
  private final String taskQueue;

  public TemporalWorkflowStarter(WorkflowClient client, TemporalProperties properties) {
    this.client = client;
    this.taskQueue = properties.taskQueue();
  }

  public void start(ExchangeWorkflowStart start) {
    var options = WorkflowOptions.newBuilder()
      .setWorkflowId(start.exchangeId().toString())
      .setTaskQueue(taskQueue)
      .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
      .build();
    var workflow = client.newWorkflowStub(ExchangeWorkflow.class, options);
    try {
      WorkflowClient.start(workflow::run, start);
      log.info("Exchange Workflow started exchangeId={}", start.exchangeId());
    } catch (WorkflowExecutionAlreadyStarted e) {
      log.info("Exchange Workflow already started exchangeId={}", start.exchangeId());
    }
  }
}
