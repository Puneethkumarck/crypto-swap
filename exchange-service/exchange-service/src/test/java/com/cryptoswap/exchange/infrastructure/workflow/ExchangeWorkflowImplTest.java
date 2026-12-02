package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSignal;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.InOrder;
import org.mockito.Mockito;

// On Temporal's time-skipping test environment (ADR-0024): sleeping the environment moves Workflow time
// on without waiting. The Activities are mocks, so a test decides how far each deposit has come.
class ExchangeWorkflowImplTest {

  private static final String TASK_QUEUE = "exchange-workflow-test";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final DepositSignalMapper MAPPER = Mappers.getMapper(DepositSignalMapper.class);

  private static final String POSTING_REFERENCE = postingReference(EXCHANGE_ID);
  private static final Duration POSTING_TIMEOUT = Duration.ofMinutes(20);
  private static final String SCREENING_REFERENCE = screeningReference(EXCHANGE_ID);
  private static final Duration SCREENING_TIMEOUT = Duration.ofMinutes(30);

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private DepositActivities activities;
  private PostingActivities posting;
  private ScreeningActivities screening;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    activities = mock(DepositActivities.class, withSettings().withoutAnnotations());
    posting = mock(PostingActivities.class, withSettings().withoutAnnotations());
    screening = mock(ScreeningActivities.class, withSettings().withoutAnnotations());
    given(posting.requestPosting(EXCHANGE_ID)).willReturn(new ResultWait(POSTING_REFERENCE, POSTING_TIMEOUT));
    given(screening.requestScreening(EXCHANGE_ID)).willReturn(new ResultWait(SCREENING_REFERENCE, SCREENING_TIMEOUT));
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities, posting, screening);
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

  @Nested
  class WhenADepositIsSeen {

    @Test
    void shouldKeepWaitingPastTheDeadlineForConfirmations() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(2));
      signal(seenDeposit(0));

      // when
      environment.sleep(Duration.ofHours(28));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldRecordEachDepositInOrderAndRequestThePostingThenScreeningOnceConfirmed() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(0));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      InOrder inOrder = Mockito.inOrder(activities, posting, screening);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, depositSignal(0));
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, depositSignal(2));
      then(posting).should(inOrder).requestPosting(EXCHANGE_ID);
      then(screening).should(inOrder).requestScreening(EXCHANGE_ID);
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
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(activities).should().recordDeposit(EXCHANGE_ID, depositSignal(1));
      then(activities).should().recordDeposit(EXCHANGE_ID, depositSignal(2));
      then(activities).shouldHaveNoMoreInteractions();
    }

    // A deposit the Exchange does not take (another Asset, for now) leaves it Waiting, so the deadline applies.
    @Test
    void shouldStillEndItsWaitAtTheDeadlineWhenTheDepositChangedNothing() {
      // given
      var other = new SeenDeposit(OTHER_TRANSFER_ID, "a1b2", seenDeposit(0).amount(), 0);
      given(activities.recordDeposit(EXCHANGE_ID, MAPPER.toSignal(other))).willReturn(DepositProgress.WAITING);
      start(now().plus(Duration.ofHours(24)));
      signal(other);
      environment.sleep(Duration.ofHours(23));
      var beforeDeadline = status();

      // when
      environment.sleep(Duration.ofHours(1).plusSeconds(1));

      // then
      assertThat(new Statuses(beforeDeadline, status())).isEqualTo(new Statuses(
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
        WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    }
  }

  @Nested
  class WhenTheDepositIsPosted {

    @BeforeEach
    void confirmTheDeposit() {
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      // Under load the worker may reach the wait after a test has slept past its timeout, so the tests start from it.
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(posting).should().requestPosting(EXCHANGE_ID));
    }

    @Test
    void shouldApplyARecordedPostingAndThenRequestScreening() {
      // given
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      InOrder inOrder = Mockito.inOrder(posting, screening);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(posting).should(inOrder).applyPosting(EXCHANGE_ID, PostingOutcome.POSTED);
      then(screening).should(inOrder).requestScreening(EXCHANGE_ID);
      then(posting).should(never()).postingTimedOut(EXCHANGE_ID);
    }

    @Test
    void shouldApplyARefusedPostingAndNotScreenTheDeposit() {
      // given
      posted(POSTING_REFERENCE, PostingOutcome.REFUSED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(posting).should().applyPosting(EXCHANGE_ID, PostingOutcome.REFUSED);
      then(screening).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyARedeliveredResultOnce() {
      // given
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(posting).should().requestPosting(EXCHANGE_ID);
      then(posting).should().applyPosting(EXCHANGE_ID, PostingOutcome.POSTED);
      then(posting).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldIgnoreAResultForAnotherReference() {
      // given
      posted(EXCHANGE_ID + ":OTHER", PostingOutcome.POSTED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(posting).should(never()).applyPosting(EXCHANGE_ID, PostingOutcome.POSTED);
      then(screening).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAndKeepWaitingWhenNoResultComesInTime() {
      // when
      environment.sleep(POSTING_TIMEOUT.plusMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(posting).should().postingTimedOut(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(screening).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyAResultThatArrivesAfterTheTimeout() {
      // given
      environment.sleep(POSTING_TIMEOUT.plusHours(5));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      InOrder inOrder = Mockito.inOrder(posting);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(posting).should(inOrder).postingTimedOut(EXCHANGE_ID);
      then(posting).should(inOrder).applyPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    }
  }

  @Nested
  class WhenTheDepositIsScreened {

    @BeforeEach
    void confirmAndPostTheDeposit() {
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      // Under load the worker may reach the wait after a test has slept past its timeout, so the tests start from it.
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(screening).should().requestScreening(EXCHANGE_ID));
    }

    @ParameterizedTest
    @EnumSource(ScreeningDecision.class)
    void shouldApplyTheDecisionForItsReferenceAndComplete(ScreeningDecision decision) {
      // given
      screened(SCREENING_REFERENCE, decision);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(screening).should().applyScreening(EXCHANGE_ID, decision);
      then(screening).should(never()).screeningTimedOut(EXCHANGE_ID);
    }

    @Test
    void shouldApplyARedeliveredDecisionOnce() {
      // given
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(screening).should().requestScreening(EXCHANGE_ID);
      then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
      then(screening).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldApplyOnlyTheFirstDecisionForItsReference() {
      // given
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
      then(screening).should(never()).applyScreening(EXCHANGE_ID, ScreeningDecision.PROCEED);
    }

    @Test
    void shouldIgnoreADecisionForAnotherReference() {
      // given
      screened(EXCHANGE_ID + ":OTHER", ScreeningDecision.PROCEED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(screening).should(never()).applyScreening(EXCHANGE_ID, ScreeningDecision.PROCEED);
    }

    @Test
    void shouldStopForAnOperatorAndKeepWaitingWhenNoDecisionComesInTime() {
      // when
      environment.sleep(SCREENING_TIMEOUT.plusMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(screening).should().screeningTimedOut(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldApplyADecisionThatArrivesAfterTheTimeout() {
      // given
      environment.sleep(SCREENING_TIMEOUT.plusHours(5));
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);
      InOrder inOrder = Mockito.inOrder(screening);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(screening).should(inOrder).screeningTimedOut(EXCHANGE_ID);
      then(screening).should(inOrder).applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
    }
  }

  // Results that reach the Workflow before it asks for them are kept and applied once it waits for them.
  @Test
  void shouldApplyResultsThatArriveBeforeTheirWait() {
    // given
    given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
    start(now().plus(Duration.ofHours(24)));
    screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
    posted(POSTING_REFERENCE, PostingOutcome.POSTED);
    signal(seenDeposit(2));

    // when
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // then
    then(posting).should().applyPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.PROCEED);
  }

  private void posted(String reference, PostingOutcome outcome) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
      .depositPosted(new PostingSignal(reference, outcome));
  }

  private void screened(String reference, ScreeningDecision decision) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
      .depositScreened(new ScreeningSignal(reference, decision));
  }

  private void signal(SeenDeposit deposit) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(MAPPER.toSignal(deposit));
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
