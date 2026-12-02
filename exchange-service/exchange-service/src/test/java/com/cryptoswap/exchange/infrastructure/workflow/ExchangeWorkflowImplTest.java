package com.cryptoswap.exchange.infrastructure.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// On Temporal's time-skipping test environment (ADR-0024): sleeping the environment moves Workflow time
// on without waiting.
class ExchangeWorkflowImplTest {

  private static final String TASK_QUEUE = "exchange-workflow-test";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    environment.newWorker(TASK_QUEUE).registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    environment.start();
    client = environment.getWorkflowClient();
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Test
  void shouldStillWaitAnHourBeforeTheDeadline() {
    // given
    start(now().plus(Duration.ofHours(24)));

    // when
    environment.sleep(Duration.ofHours(23));

    // then
    assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
  }

  @Test
  void shouldEndItsWaitAtTheDeadline() {
    // given
    start(now().plus(Duration.ofHours(24)));

    // when
    environment.sleep(Duration.ofHours(24).plusSeconds(1));

    // then
    assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
  }

  @Test
  void shouldRunItsTimerToTheExchangesDeadlineWhenTheStartLags() {
    // given
    // The Exchange was created an hour before its Workflow starts.
    var deadline = now().plus(Duration.ofHours(24));
    environment.sleep(Duration.ofHours(1));
    start(deadline);
    environment.sleep(Duration.ofHours(22).plusMinutes(59));
    var beforeDeadline = status();

    // when
    environment.sleep(Duration.ofMinutes(1).plusSeconds(1));

    // then
    assertThat(new Statuses(beforeDeadline, status())).isEqualTo(new Statuses(
      WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
      WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
  }

  // Waits for the Workflow to end rather than sleeping a second and asking: under load the worker may not
  // have run the first Workflow task within that second. Waiting skips time to any timer, so the Workflow
  // time that passed shows whether it armed one.
  @Test
  void shouldEndItsWaitAtOnceWhenTheDeadlineHasPassed() {
    // given
    start(now().minus(Duration.ofMinutes(5)));

    // when
    var actual = workflowTimeToEnd();

    // then
    assertThat(actual).isLessThan(Duration.ofMinutes(1));
  }

  private void start(Instant deadline) {
    var workflow = client.newWorkflowStub(ExchangeWorkflow.class,
      WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(EXCHANGE_ID.toString()).build());
    WorkflowClient.start(workflow::run, new ExchangeWorkflowStart(EXCHANGE_ID, deadline));
  }

  private Duration workflowTimeToEnd() {
    var startedAt = now();
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);
    return Duration.between(startedAt, now());
  }

  private Instant now() {
    return Instant.ofEpochMilli(environment.currentTimeMillis());
  }

  private WorkflowExecutionStatus status() {
    var request = DescribeWorkflowExecutionRequest.newBuilder()
      .setNamespace(environment.getNamespace())
      .setExecution(WorkflowExecution.newBuilder().setWorkflowId(EXCHANGE_ID.toString()))
      .build();
    return environment.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(request)
      .getWorkflowExecutionInfo().getStatus();
  }

  private record Statuses(WorkflowExecutionStatus beforeDeadline, WorkflowExecutionStatus atDeadline) {
  }
}
