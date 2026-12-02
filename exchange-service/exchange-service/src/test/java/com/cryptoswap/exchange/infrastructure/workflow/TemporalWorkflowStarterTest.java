package com.cryptoswap.exchange.infrastructure.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.application.config.TemporalProperties;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.testing.TestWorkflowEnvironment;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// The outbox relays a start at least once, so a Workflow already started, running or closed, counts as
// started and none is started again (ADR-0024).
class TemporalWorkflowStarterTest {

  private static final String TASK_QUEUE = "exchange-workflow-test";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");

  private TestWorkflowEnvironment environment;
  private TemporalWorkflowStarter starter;

  // The expiry answers that the late-deposit window has already ended, so a Workflow with no deposit closes at its
  // deadline.
  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    var activities = mock(DepositActivities.class, withSettings().withoutAnnotations());
    given(activities.expire(EXCHANGE_ID)).willReturn(Instant.EPOCH);
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities);
    environment.start();
    starter = new TemporalWorkflowStarter(environment.getWorkflowClient(),
      new TemporalProperties("in-process", environment.getNamespace(), TASK_QUEUE));
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Test
  void shouldStartTheWorkflowUnderTheExchangeId() {
    // when
    starter.start(new ExchangeWorkflowStart(EXCHANGE_ID, now().plus(Duration.ofHours(24))));

    // then
    assertThat(execution().status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
  }

  @Test
  void shouldCountARunningWorkflowAsStarted() {
    // given
    var start = new ExchangeWorkflowStart(EXCHANGE_ID, now().plus(Duration.ofHours(24)));
    starter.start(start);
    var first = execution();

    // when
    starter.start(start);

    // then
    assertThat(execution()).isEqualTo(first);
  }

  @Test
  void shouldNotStartAClosedWorkflowAgain() {
    // given
    var start = new ExchangeWorkflowStart(EXCHANGE_ID, now().plus(Duration.ofHours(1)));
    starter.start(start);
    environment.sleep(Duration.ofHours(2));
    var closed = execution();

    // when
    starter.start(start);

    // then
    assertThat(execution()).isEqualTo(closed);
  }

  private Instant now() {
    return Instant.ofEpochMilli(environment.currentTimeMillis());
  }

  // The run a Workflow ID names now, and its status.
  private Execution execution() {
    var request = DescribeWorkflowExecutionRequest.newBuilder()
      .setNamespace(environment.getNamespace())
      .setExecution(WorkflowExecution.newBuilder().setWorkflowId(EXCHANGE_ID.toString()))
      .build();
    var info = environment.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(request)
      .getWorkflowExecutionInfo();
    return new Execution(info.getExecution().getRunId(), info.getStatus());
  }

  private record Execution(String runId, WorkflowExecutionStatus status) {
  }
}
