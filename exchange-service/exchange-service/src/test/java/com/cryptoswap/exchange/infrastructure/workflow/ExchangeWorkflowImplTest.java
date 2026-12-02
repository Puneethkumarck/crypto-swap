package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSignal;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.InOrder;
import org.mockito.Mockito;

// On Temporal's time-skipping test environment (ADR-0024): sleeping the environment moves Workflow time
// on without waiting. The Activities are a mock, so a test decides how far each deposit has come; the expiry
// answers that the late-deposit window ends 7 days after the deadline, as the service ships. A test that reaches
// the expiry does not wait on the Workflow's result: while it waits, the environment skips time to the next timer
// without waiting for the expiry Activity, and the Workflow does not end. It sleeps the environment instead.
class ExchangeWorkflowImplTest {

  private static final String TASK_QUEUE = "exchange-workflow-test";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final DepositSignalMapper MAPPER = Mappers.getMapper(DepositSignalMapper.class);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofDays(7);
  private static final Duration PATIENCE = Duration.ofSeconds(30);

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private DepositActivities activities;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    activities = mock(DepositActivities.class, withSettings().withoutAnnotations());
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities);
    environment.start();
    client = environment.getWorkflowClient();
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Nested
  class WhenNoDepositArrives {

    @Test
    void shouldNotExpireTheExchangeAnHourBeforeTheDeadline() {
      // given
      start(now().plus(Duration.ofHours(24)));

      // when
      environment.sleep(Duration.ofHours(23));

      // then
      assertThat(new Progress(status(), expiries()))
        .isEqualTo(new Progress(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 0));
    }

    @Test
    void shouldExpireTheExchangeAtTheDeadlineAndKeepWaiting() {
      // given
      start(now().plus(Duration.ofHours(24)));

      // when
      environment.sleep(Duration.ofHours(24).plusSeconds(1));

      // then
      assertThat(new Progress(status(), expiries()))
        .isEqualTo(new Progress(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 1));
    }

    @Test
    void shouldRunItsTimerToTheExchangesDeadlineWhenTheStartLags() {
      // given
      // The Exchange was created an hour before its Workflow starts.
      var deadline = now().plus(Duration.ofHours(24));
      environment.sleep(Duration.ofHours(1));
      start(deadline);
      environment.sleep(Duration.ofHours(22).plusMinutes(59));
      var beforeDeadline = expiries();

      // when
      environment.sleep(Duration.ofMinutes(1).plusSeconds(1));

      // then
      assertThat(new Expiries(beforeDeadline, expiries())).isEqualTo(new Expiries(0, 1));
    }

    // Under load the worker may not have run the first Workflow task within the minute, so the test waits for
    // the expiry in real time; Workflow time stays within the minute, far short of any 24-hour timer.
    @Test
    void shouldExpireTheExchangeAtOnceWhenTheDeadlineHasPassed() {
      // given
      start(now().minus(Duration.ofMinutes(5)));

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(PATIENCE).untilAsserted(() -> assertThat(expiries()).isEqualTo(1));
    }

    @Test
    void shouldStillWaitForADepositAnHourBeforeTheWindowEnds() {
      // given
      start(now().plus(Duration.ofHours(24)));

      // when
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(6)).plus(Duration.ofHours(23)));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldCompleteWithTheExchangeExpiredWhenTheWindowEnds() {
      // given
      start(now().plus(Duration.ofHours(24)));

      // when
      environment.sleep(Duration.ofHours(24).plus(LATE_DEPOSIT_WINDOW).plusSeconds(1));

      // then
      assertThat(new Ending(status(), expiries(), depositsRecorded()))
        .isEqualTo(new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED, 1, 0));
    }
  }

  @Nested
  class WhenADepositIsSeen {

    @Test
    void shouldKeepWaitingPastTheDeadlineForConfirmationsWithoutExpiring() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(2));
      signal(seenDeposit(0));

      // when
      environment.sleep(Duration.ofHours(28));

      // then
      assertThat(new Progress(status(), expiries()))
        .isEqualTo(new Progress(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 0));
    }

    @Test
    void shouldRecordEachDepositInOrderAndEndOnceConfirmed() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(0));
      signal(seenDeposit(2));
      InOrder inOrder = Mockito.inOrder(activities);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, depositSignal(0));
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, depositSignal(2));
    }

    @Test
    void shouldRecordARedeliveredOrStaleDepositOnce() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(1))).willReturn(DepositProgress.CONFIRMING);
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(1));
      signal(seenDeposit(1));
      signal(seenDeposit(0));
      signal(seenDeposit(2));

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(activities).should().recordDeposit(EXCHANGE_ID, depositSignal(1));
      then(activities).should().recordDeposit(EXCHANGE_ID, depositSignal(2));
      then(activities).shouldHaveNoMoreInteractions();
    }

    // A deposit the Exchange does not take (another Asset, for now) leaves it Waiting, so the deadline applies.
    @Test
    void shouldStillExpireTheExchangeAtTheDeadlineWhenTheDepositChangedNothing() {
      // given
      var other = new SeenDeposit(OTHER_TRANSFER_ID, "a1b2", seenDeposit(0).amount(), 0);
      given(activities.recordDeposit(EXCHANGE_ID, MAPPER.toSignal(other))).willReturn(DepositProgress.WAITING);
      start(now().plus(Duration.ofHours(24)));
      signal(other);
      environment.sleep(Duration.ofHours(23));
      var beforeDeadline = expiries();

      // when
      environment.sleep(Duration.ofHours(1).plusSeconds(1));

      // then
      assertThat(new Expiries(beforeDeadline, expiries())).isEqualTo(new Expiries(0, 1));
    }
  }

  @Nested
  class WhenADepositArrivesLate {

    @Test
    void shouldRecordItAfterTheExpiryAndWaitForItsConfirmationsPastTheWindow() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(3)));
      signal(seenDeposit(0));
      InOrder inOrder = Mockito.inOrder(activities);

      // when
      environment.sleep(Duration.ofDays(5));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(activities).should(inOrder).expire(EXCHANGE_ID);
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, depositSignal(0));
    }

    @Test
    void shouldCompleteOnceALateDepositIsConfirmed() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(1)));
      signal(seenDeposit(2));

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(PATIENCE).untilAsserted(() -> assertThat(status())
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    }

    // A late deposit the Exchange does not take leaves it Expired, so the window still ends.
    @Test
    void shouldStillCompleteWhenTheWindowEndsAfterALateDepositChangedNothing() {
      // given
      var other = new SeenDeposit(OTHER_TRANSFER_ID, "a1b2", seenDeposit(0).amount(), 0);
      given(activities.recordDeposit(EXCHANGE_ID, MAPPER.toSignal(other))).willReturn(DepositProgress.WAITING);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(1)));
      signal(other);
      environment.sleep(Duration.ofDays(5).plusHours(23));
      var beforeWindowEnds = status();

      // when
      environment.sleep(Duration.ofHours(1).plusSeconds(1));

      // then
      assertThat(new Statuses(beforeWindowEnds, status())).isEqualTo(new Statuses(
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    }
  }

  private void signal(SeenDeposit deposit) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(MAPPER.toSignal(deposit));
  }

  // The expiry answers the end of the late-deposit window, from the deadline, as the service does.
  private void start(Instant deadline) {
    given(activities.expire(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW));
    var workflow = client.newWorkflowStub(ExchangeWorkflow.class,
      WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(EXCHANGE_ID.toString()).build());
    WorkflowClient.start(workflow::run, new ExchangeWorkflowStart(EXCHANGE_ID, deadline));
  }

  private Instant now() {
    return Instant.ofEpochMilli(environment.currentTimeMillis());
  }

  private long expiries() {
    return invocationsOf("expire");
  }

  private long depositsRecorded() {
    return invocationsOf("recordDeposit");
  }

  private long invocationsOf(String method) {
    return Mockito.mockingDetails(activities).getInvocations().stream()
      .filter(invocation -> invocation.getMethod().getName().equals(method))
      .count();
  }

  private WorkflowExecutionStatus status() {
    var request = DescribeWorkflowExecutionRequest.newBuilder()
      .setNamespace(environment.getNamespace())
      .setExecution(WorkflowExecution.newBuilder().setWorkflowId(EXCHANGE_ID.toString()))
      .build();
    return environment.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(request)
      .getWorkflowExecutionInfo().getStatus();
  }

  private record Progress(WorkflowExecutionStatus status, long expiries) {
  }

  private record Ending(WorkflowExecutionStatus status, long expiries, long depositsRecorded) {
  }

  private record Expiries(long beforeDeadline, long atDeadline) {
  }

  private record Statuses(WorkflowExecutionStatus before, WorkflowExecutionStatus after) {
  }
}
