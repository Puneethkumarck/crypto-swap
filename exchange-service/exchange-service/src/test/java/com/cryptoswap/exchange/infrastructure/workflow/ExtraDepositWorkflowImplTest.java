package com.cryptoswap.exchange.infrastructure.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExtraDepositWorkflowImplTest {

  private static final String TASK_QUEUE = "extra-deposit-workflow-test";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final String TRANSFER_ID = "c3d4e5f6a7b8490a8b1c2d3e4f5a6b7c";
  private static final String WORKFLOW_ID = ExtraDeposit.workflowIdOf(EXCHANGE_ID, TRANSFER_ID);
  private static final String PREFIX = EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(TRANSFER_ID);
  private static final Duration POSTING_TIMEOUT = Duration.ofMinutes(20);
  private static final Duration RETURN_TIMEOUT = Duration.ofHours(2);
  private static final ExtraDepositStep AWAITS_POSTING = ExtraDepositStep.waitingFor(
    new ResultWait(PREFIX + ":DEPOSIT:1", POSTING_TIMEOUT));
  private static final ExtraDepositStep AWAITS_RETURN = ExtraDepositStep.waitingFor(
    new ResultWait(PREFIX + ":RETURN:1", RETURN_TIMEOUT));
  private static final PostingSignal POSTED = new PostingSignal(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED);
  private static final Duration PATIENCE = Duration.ofSeconds(10);

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private ExtraDepositActivities activities;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    activities = mock(ExtraDepositActivities.class, withSettings().withoutAnnotations());
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExtraDepositWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities,
      mock(PostingActivities.class, withSettings().withoutAnnotations()));
    environment.start();
    client = environment.getWorkflowClient();
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Test
  void shouldApplyTheScreeningDecisionOfACooldownDeposit() {
    // given
    var screening = ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":SCREENING:1", Duration.ofMinutes(30)));
    var decision = new ScreeningSignal(PREFIX + ":SCREENING:1", ScreeningDecision.PROCEED);
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(screening, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    stub().screeningResult(decision);

    // then
    awaitClosed();
    then(activities).should().applyScreening(EXCHANGE_ID, TRANSFER_ID, decision);
  }

  @Test
  void shouldApplyAnEarlierScreeningRequestsDecisionWhileAwaitingTheRetry() {
    // given
    var retried = ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":SCREENING:2", Duration.ofMinutes(30)));
    var late = new ScreeningSignal(PREFIX + ":SCREENING:1", ScreeningDecision.HOLD);
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(retried, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    stub().screeningResult(late);

    // then
    awaitClosed();
    then(activities).should().applyScreening(EXCHANGE_ID, TRANSFER_ID, late);
  }

  @Test
  void shouldApplyTheDecisionOnTheRefundAddressThenAskForTheNextStep() {
    // given
    var screening = ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":ADDRESS:1", Duration.ofMinutes(30)));
    var decision = new ScreeningSignal(PREFIX + ":ADDRESS:1", ScreeningDecision.PROCEED);
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(screening, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    stub().screeningResult(decision);

    // then
    awaitClosed();
    then(activities).should().applyScreening(EXCHANGE_ID, TRANSFER_ID, decision);
    then(activities).should(times(2)).next(EXCHANGE_ID, TRANSFER_ID);
  }

  @Test
  void shouldMarkTheRefundAddressScreeningDelayedAndStillApplyALateDecision() {
    // given
    var screening = ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":ADDRESS:1", Duration.ofMinutes(30)));
    var late = new ScreeningSignal(PREFIX + ":ADDRESS:1", ScreeningDecision.REFUSE);
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(screening, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    environment.sleep(Duration.ofMinutes(90));
    stub().screeningResult(late);

    // then
    awaitClosed();
    then(activities).should().timedOut(EXCHANGE_ID, TRANSFER_ID, PREFIX + ":ADDRESS:1");
    then(activities).should().applyScreening(EXCHANGE_ID, TRANSFER_ID, late);
  }

  @Test
  void shouldAskAgainWhenAnOperatorActsOnAStoppedRefundScreening() {
    // given
    var again = ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":ADDRESS:2", Duration.ofMinutes(30)));
    var decision = new ScreeningSignal(PREFIX + ":ADDRESS:2", ScreeningDecision.PROCEED);
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE, again,
      ExtraDepositStep.SETTLED);
    signalWithStart();
    environment.sleep(Duration.ofDays(1));

    // when
    stub().changed();
    stub().screeningResult(decision);

    // then
    awaitClosed();
    then(activities).should().applyScreening(EXCHANGE_ID, TRANSFER_ID, decision);
    then(activities).should(times(3)).next(EXCHANGE_ID, TRANSFER_ID);
  }

  @Test
  void shouldIgnoreADepositScreeningDecisionWhileTheRefundAddressIsScreened() {
    // given
    var screening = ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":ADDRESS:1", Duration.ofMinutes(30)));
    var other = new ScreeningSignal(PREFIX + ":SCREENING:1", ScreeningDecision.PROCEED);
    var decision = new ScreeningSignal(PREFIX + ":ADDRESS:1", ScreeningDecision.PROCEED);
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(screening, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    stub().screeningResult(other);
    stub().screeningResult(decision);

    // then
    awaitClosed();
    then(activities).should(never()).applyScreening(EXCHANGE_ID, TRANSFER_ID, other);
    then(activities).should().applyScreening(EXCHANGE_ID, TRANSFER_ID, decision);
  }

  @Test
  void shouldReleaseTheAddressOnlyOnceTheRestartedCooldownEnds() {
    // given
    var releaseAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.settledReleasingAt(releaseAt));
    signalWithStart();

    // when
    environment.sleep(Duration.ofDays(6).plusHours(23));

    // then
    then(activities).should(never()).releaseAddressAfterCooldown(any(), anyString(), any());
    assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    environment.sleep(Duration.ofHours(2));
    awaitClosed();
    then(activities).should().releaseAddressAfterCooldown(EXCHANGE_ID, TRANSFER_ID, releaseAt);
  }

  @Test
  void shouldWakeAWaitingDepositOnlyOnceTheHoldingMoveDelayHasPassed() {
    // given
    var wakeAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.waitingUntil(wakeAt),
      ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    environment.sleep(Duration.ofDays(6).plusHours(23));

    // then
    then(activities).should(never()).wakeUp(EXCHANGE_ID, TRANSFER_ID, wakeAt);
    assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    environment.sleep(Duration.ofHours(2));
    awaitClosed();
    then(activities).should().wakeUp(EXCHANGE_ID, TRANSFER_ID, wakeAt);
  }

  @Test
  void shouldAskAgainWithoutWakingWhenTheRecordChangesBeforeTheWakeUp() {
    // given
    var wakeAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.waitingUntil(wakeAt),
      ExtraDepositStep.SETTLED);
    signalWithStart();
    environment.sleep(Duration.ofDays(2));

    // when
    stub().changed();

    // then
    awaitClosed();
    then(activities).should(never()).wakeUp(EXCHANGE_ID, TRANSFER_ID, wakeAt);
    then(activities).should(times(2)).next(EXCHANGE_ID, TRANSFER_ID);
  }

  @Test
  void shouldWakeAtOnceWhenTheWakeUpHasAlreadyPassed() {
    // given
    var wakeAt = Instant.ofEpochMilli(environment.currentTimeMillis()).minus(Duration.ofHours(1));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.waitingUntil(wakeAt),
      ExtraDepositStep.SETTLED);

    // when
    signalWithStart();

    // then
    awaitClosed();
    then(activities).should().wakeUp(EXCHANGE_ID, TRANSFER_ID, wakeAt);
  }

  @Test
  void shouldEndAtOnceForARecordAlreadySettled() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.SETTLED);

    // when
    signalWithStart();

    // then
    awaitClosed();
    then(activities).should().next(EXCHANGE_ID, TRANSFER_ID);
    then(activities).shouldHaveNoMoreInteractions();
  }

  @Test
  void shouldApplyTheAwaitedPostingThenAskForTheNextStep() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(AWAITS_POSTING, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    stub().postingResult(POSTED);

    // then
    awaitClosed();
    then(activities).should().applyPosting(EXCHANGE_ID, TRANSFER_ID, POSTED);
    then(activities).should(never()).timedOut(any(), anyString(), anyString());
  }

  @Test
  void shouldIgnoreAResultForAnotherReference() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(AWAITS_POSTING);
    signalWithStart();

    // when
    stub().postingResult(new PostingSignal(PREFIX + ":DEPOSIT:2", PostingOutcome.POSTED));
    environment.sleep(Duration.ofMinutes(1));

    // then
    then(activities).should(never()).applyPosting(any(), anyString(), any());
    assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
  }

  @Test
  void shouldMarkTheStepDelayedOnceAfterItsTimeoutAndStillApplyALateResult() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(AWAITS_POSTING, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    environment.sleep(POSTING_TIMEOUT.multipliedBy(3));
    stub().postingResult(POSTED);

    // then
    awaitClosed();
    then(activities).should().timedOut(EXCHANGE_ID, TRANSFER_ID, PREFIX + ":DEPOSIT:1");
    then(activities).should().applyPosting(EXCHANGE_ID, TRANSFER_ID, POSTED);
  }

  @Test
  void shouldAskAgainWhenTheRecordChangesWhileWaitingForAnOperator() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.SETTLED);
    signalWithStart();
    environment.sleep(Duration.ofDays(3));

    // when
    stub().changed();

    // then
    awaitClosed();
    then(activities).should(times(2)).next(EXCHANGE_ID, TRANSFER_ID);
  }

  @Test
  void shouldAskAgainWhenAnOperatorRetriesADelayedStep() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(AWAITS_POSTING, AWAITS_POSTING,
      ExtraDepositStep.SETTLED);
    signalWithStart();
    environment.sleep(POSTING_TIMEOUT.plusMinutes(1));

    // when
    stub().changed();
    stub().postingResult(POSTED);

    // then
    awaitClosed();
    then(activities).should(times(3)).next(EXCHANGE_ID, TRANSFER_ID);
    then(activities).should().applyPosting(EXCHANGE_ID, TRANSFER_ID, POSTED);
  }

  @Test
  void shouldApplyTheReturnsResult() {
    // given
    var returned = new TransferSignal(PREFIX + ":RETURN:1", TransferOutcome.COMPLETED, "0xreturn", null, null);
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(AWAITS_RETURN, ExtraDepositStep.SETTLED);
    signalWithStart();

    // when
    stub().transferResult(returned);

    // then
    awaitClosed();
    then(activities).should().applyTransfer(EXCHANGE_ID, TRANSFER_ID, returned);
  }

  @Test
  void shouldNotStartAgainOnceClosed() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.SETTLED);
    signalWithStart();
    awaitClosed();

    // when / then
    assertThatThrownBy(this::signalWithStart)
      .isInstanceOf(WorkflowExecutionAlreadyStarted.class);
  }

  private void signalWithStart() {
    var options = WorkflowOptions.newBuilder()
      .setWorkflowId(WORKFLOW_ID)
      .setTaskQueue(TASK_QUEUE)
      .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE_FAILED_ONLY)
      .build();
    var workflow = client.newWorkflowStub(ExtraDepositWorkflow.class, options);
    var request = client.newSignalWithStartRequest();
    request.add(workflow::run, new ExtraDepositStart(EXCHANGE_ID, TRANSFER_ID));
    request.add(workflow::changed);
    client.signalWithStart(request);
  }

  private ExtraDepositWorkflow stub() {
    return client.newWorkflowStub(ExtraDepositWorkflow.class, WORKFLOW_ID);
  }

  private void awaitClosed() {
    await().atMost(PATIENCE).until(() -> status() == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
  }

  private WorkflowExecutionStatus status() {
    return environment.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(
      DescribeWorkflowExecutionRequest.newBuilder()
        .setNamespace(environment.getNamespace())
        .setExecution(WorkflowExecution.newBuilder().setWorkflowId(WORKFLOW_ID).build())
        .build())
      .getWorkflowExecutionInfo().getStatus();
  }
}
