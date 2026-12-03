package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSignal;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.venueCreditReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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

  private static final String POSTING_REFERENCE = postingReference(EXCHANGE_ID);
  private static final Duration POSTING_TIMEOUT = Duration.ofMinutes(20);
  private static final String SCREENING_REFERENCE = screeningReference(EXCHANGE_ID);
  private static final Duration SCREENING_TIMEOUT = Duration.ofMinutes(30);
  private static final String SWEEP_REFERENCE = sweepReference(EXCHANGE_ID);
  private static final Duration SWEEP_TIMEOUT = Duration.ofHours(2);
  private static final String CREDIT_REFERENCE = venueCreditReference(EXCHANGE_ID);
  private static final Duration CREDIT_TIMEOUT = Duration.ofHours(3);
  private static final String SWEEP_POSTING_REFERENCE = sweepPostingReference(EXCHANGE_ID);
  private static final TransferSignal COMPLETED = new TransferSignal(SWEEP_REFERENCE, TransferOutcome.COMPLETED,
    SOME_SWEEP_HASH, SOME_SWEEP_FEE.value(), SOME_SWEEP_FEE.asset());
  private static final TransferSignal FAILED = new TransferSignal(SWEEP_REFERENCE, TransferOutcome.FAILED, null,
    null, null);

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private DepositActivities activities;
  private PostingActivities posting;
  private ScreeningActivities screening;
  private SweepActivities sweep;
  private VenueCreditActivities venueCredit;
  private SweepPostingActivities sweepPosting;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    activities = mock(DepositActivities.class, withSettings().withoutAnnotations());
    posting = mock(PostingActivities.class, withSettings().withoutAnnotations());
    screening = mock(ScreeningActivities.class, withSettings().withoutAnnotations());
    given(posting.requestPosting(EXCHANGE_ID)).willReturn(new ResultWait(POSTING_REFERENCE, POSTING_TIMEOUT));
    given(screening.requestScreening(EXCHANGE_ID)).willReturn(new ResultWait(SCREENING_REFERENCE, SCREENING_TIMEOUT));
    sweep = mock(SweepActivities.class, withSettings().withoutAnnotations());
    venueCredit = mock(VenueCreditActivities.class, withSettings().withoutAnnotations());
    sweepPosting = mock(SweepPostingActivities.class, withSettings().withoutAnnotations());
    given(sweep.requestSweep(EXCHANGE_ID)).willReturn(new ResultWait(SWEEP_REFERENCE, SWEEP_TIMEOUT));
    given(venueCredit.requestVenueCredit(EXCHANGE_ID)).willReturn(new ResultWait(CREDIT_REFERENCE, CREDIT_TIMEOUT));
    given(sweepPosting.requestSweepPosting(EXCHANGE_ID)).willReturn(new ResultWait(SWEEP_POSTING_REFERENCE,
      POSTING_TIMEOUT));
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities, posting, screening, sweep, venueCredit, sweepPosting);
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
    void shouldRecordEachDepositInOrderAndRequestThePostingThenScreeningOnceConfirmed() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(0));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);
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
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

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
    void shouldRecordALateDepositInTheLedgerOnceItIsConfirmed() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(1)));
      signal(seenDeposit(2));

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(PATIENCE).untilAsserted(() -> then(posting).should().requestPosting(EXCHANGE_ID));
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

  @Nested
  class WhenADepositIsDropped {

    @Test
    void shouldExpireTheExchangeAtItsDeadlineWhenItsDepositIsDroppedBeforeIt() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.WAITING);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(1));
      signal(seenDeposit(0));
      environment.sleep(Duration.ofHours(1));
      dropped(SOME_TRANSFER_ID);
      environment.sleep(Duration.ofHours(21));
      var beforeDeadline = expiries();

      // when
      environment.sleep(Duration.ofHours(1).plusSeconds(1));

      // then
      assertThat(new Expiries(beforeDeadline, expiries())).isEqualTo(new Expiries(0, 1));
    }

    // Under load the worker may not have run the Workflow task within the minute, so the test waits in real time.
    @Test
    void shouldExpireTheExchangeAtOnceWhenItsDepositIsDroppedAfterTheDeadline() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.WAITING);
      start(now().plus(Duration.ofHours(24)));
      environment.sleep(Duration.ofHours(2));
      signal(seenDeposit(0));
      environment.sleep(Duration.ofHours(28));
      dropped(SOME_TRANSFER_ID);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(PATIENCE).untilAsserted(() -> assertThat(expiries()).isEqualTo(1));
    }

    @Test
    void shouldExpireTheExchangeAgainAndCompleteWhenTheWindowEndsAfterALateDepositIsDropped() {
      // given
      var deadline = now().plus(Duration.ofHours(24));
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.WAITING);
      start(deadline);
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(3)));
      signal(seenDeposit(0));
      environment.sleep(Duration.ofDays(1));
      dropped(SOME_TRANSFER_ID);
      environment.sleep(Duration.ofDays(2).plusHours(23));
      var beforeWindowEnds = new Ending(status(), expiries(), depositsRecorded());

      // when
      environment.sleep(Duration.ofHours(1).plusSeconds(1));

      // then
      assertThat(List.of(beforeWindowEnds, new Ending(status(), expiries(), depositsRecorded()))).containsExactly(
        new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 2, 1),
        new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED, 2, 1));
    }

    @Test
    void shouldNeverRecordADepositReportedAfterItsDrop() {
      // given
      start(now().plus(Duration.ofHours(24)));
      dropped(SOME_TRANSFER_ID);
      signal(seenDeposit(0));

      // when
      environment.sleep(Duration.ofHours(1));

      // then
      assertThat(new Calls(depositsRecorded(), invocationsOf("dropDeposit"))).isEqualTo(new Calls(0, 0));
    }

    @Test
    void shouldApplyAReplacementSeenBeforeTheDropOnceTheExchangeWaitsAgain() {
      // given
      var replacement = depositSignal(OTHER_TRANSFER_ID, 1);
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.recordDeposit(EXCHANGE_ID, replacement)).willReturn(DepositProgress.CONFIRMING);
      given(activities.dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.WAITING);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(0));
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(replacement);
      dropped(SOME_TRANSFER_ID);
      InOrder inOrder = Mockito.inOrder(activities);

      // when
      environment.sleep(Duration.ofHours(1));

      // then
      await().atMost(PATIENCE).untilAsserted(() -> assertThat(depositsRecorded()).isEqualTo(3));
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, depositSignal(0));
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, replacement);
      then(activities).should(inOrder).dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID);
      then(activities).should(inOrder).recordDeposit(EXCHANGE_ID, replacement);
    }

    @Test
    void shouldApplyARedeliveredDropOnce() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.WAITING);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(0));
      dropped(SOME_TRANSFER_ID);
      dropped(SOME_TRANSFER_ID);

      // when
      environment.sleep(Duration.ofHours(1));

      // then
      await().atMost(PATIENCE).untilAsserted(() -> assertThat(invocationsOf("dropDeposit")).isEqualTo(1));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldHaveTheActivityAlertForADropOnceTheDepositIsConfirmed() {
      // given
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      given(activities.dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(posting).should().requestPosting(EXCHANGE_ID));
      dropped(SOME_TRANSFER_ID);
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(activities).should().dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID);
      then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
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
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);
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
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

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
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);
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
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldApplyAHoldOrRefusalForItsReferenceAndComplete(ScreeningDecision decision) {
      // given
      screened(SCREENING_REFERENCE, decision);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(screening).should().applyScreening(EXCHANGE_ID, decision);
      then(screening).should(never()).screeningTimedOut(EXCHANGE_ID);
      then(sweep).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyProceedAndThenRequestTheSweep() {
      // given
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      InOrder inOrder = Mockito.inOrder(screening, sweep);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));
      then(screening).should(inOrder).applyScreening(EXCHANGE_ID, ScreeningDecision.PROCEED);
      then(sweep).should(inOrder).requestSweep(EXCHANGE_ID);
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

  @Nested
  class WhenTheDepositIsSwept {

    @BeforeEach
    void screenTheDepositClear() {
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      // Under load the worker may reach the wait after a test has slept past its timeout, so the tests start from it.
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));
    }

    @Test
    void shouldAskForTheCreditOnACompletedSweepAndPostTheSweepOnceCredited() {
      // given
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(sweep, venueCredit, sweepPosting);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(sweep).should(inOrder).applySweep(EXCHANGE_ID, COMPLETED);
      then(venueCredit).should(inOrder).requestVenueCredit(EXCHANGE_ID);
      then(venueCredit).should(inOrder).applyVenueCredit(EXCHANGE_ID);
      then(sweepPosting).should(inOrder).requestSweepPosting(EXCHANGE_ID);
      then(sweepPosting).should(inOrder).applySweepPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    }

    @Test
    void shouldApplyAFailedSweepAndAskForNoCredit() {
      // given
      settled(FAILED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(sweep).should().applySweep(EXCHANGE_ID, FAILED);
      then(venueCredit).shouldHaveNoInteractions();
      then(sweepPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyARedeliveredTransferResultOnce() {
      // given
      settled(COMPLETED);
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(sweep).should().requestSweep(EXCHANGE_ID);
      then(sweep).should().applySweep(EXCHANGE_ID, COMPLETED);
      then(sweep).shouldHaveNoMoreInteractions();
      then(venueCredit).should().requestVenueCredit(EXCHANGE_ID);
      then(venueCredit).should().applyVenueCredit(EXCHANGE_ID);
      then(venueCredit).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldIgnoreATransferResultForAnotherReference() {
      // given
      var other = new TransferSignal(EXCHANGE_ID + ":OTHER", TransferOutcome.COMPLETED, SOME_SWEEP_HASH, null, null);
      settled(other);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(sweep).should(never()).applySweep(EXCHANGE_ID, other);
      then(venueCredit).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAndKeepWaitingWhenNoSweepResultComesInTime() {
      // when
      environment.sleep(SWEEP_TIMEOUT.plusMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweep).should().sweepTimedOut(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(venueCredit).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyASweepResultThatArrivesAfterTheTimeout() {
      // given
      environment.sleep(SWEEP_TIMEOUT.plusHours(5));
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(sweep);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(sweep).should(inOrder).sweepTimedOut(EXCHANGE_ID);
      then(sweep).should(inOrder).applySweep(EXCHANGE_ID, COMPLETED);
    }

    @Test
    void shouldStopForAnOperatorAndKeepWaitingWhenNoCreditComesInTime() {
      // given
      settled(COMPLETED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueCredit).should().requestVenueCredit(EXCHANGE_ID));

      // when
      environment.sleep(CREDIT_TIMEOUT.plusMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueCredit).should().venueCreditTimedOut(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(sweepPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyACreditThatArrivesAfterTheTimeout() {
      // given
      settled(COMPLETED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueCredit).should().requestVenueCredit(EXCHANGE_ID));
      environment.sleep(CREDIT_TIMEOUT.plusHours(5));
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(venueCredit);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(venueCredit).should(inOrder).venueCreditTimedOut(EXCHANGE_ID);
      then(venueCredit).should(inOrder).applyVenueCredit(EXCHANGE_ID);
    }

    // The deposit's Posting result is already in the Workflow, under its own reference, and does not answer the
    // sweep's.
    @Test
    void shouldNotTakeTheDepositPostingResultForTheSweepPostingResult() {
      // given
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(sweepPosting).should().requestSweepPosting(EXCHANGE_ID));

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(sweepPosting).should(never()).applySweepPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    }

    @Test
    void shouldApplyARefusedSweepPostingAndComplete() {
      // given
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(sweepPosting).should().applySweepPosting(EXCHANGE_ID, PostingOutcome.REFUSED);
    }

    @Test
    void shouldStopForAnOperatorAndKeepWaitingWhenNoSweepPostingResultComesInTime() {
      // given
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(sweepPosting).should().requestSweepPosting(EXCHANGE_ID));

      // when
      environment.sleep(POSTING_TIMEOUT.plusMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(sweepPosting).should().sweepPostingTimedOut(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }
  }

  // The sweep's request reads the Venue's funding address from venue-service first (ADR-0024): a refusal or an
  // unusable answer is not retried, other failures are retried a bounded number of times, and then the Exchange stops
  // for an operator unless an earlier attempt requested the sweep after all.
  @Nested
  class WhenTheFundingAddressCannotBeRead {

    private static final RuntimeException REFUSED = VenueServiceClientException.refused("funding address query", 400,
      "CSW-VEN-0001", "Unsupported asset", new IllegalStateException("400 from venue-service"));
    private static final RuntimeException OTHER_ASSET = VenueServiceResponseException.otherAsset("BTC", "ETH");
    private static final RuntimeException UNAVAILABLE = VenueServiceServerException.of(503,
      new IllegalStateException("503 from venue-service"));

    @Test
    void shouldStopForAnOperatorAfterOneAttemptWhenVenueServiceRefusesTheRead() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(REFUSED);
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(sweepRequests()).isEqualTo(1);
      then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(REFUSED));
      then(venueCredit).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAfterOneAttemptWhenTheAddressIsForAnotherAsset() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(OTHER_ASSET);
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(sweepRequests()).isEqualTo(1);
      then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(OTHER_ASSET));
      then(venueCredit).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAfterTenAttemptsWhenVenueServiceStaysUnavailable() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(UNAVAILABLE);
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(sweepRequests()).isEqualTo(10);
      then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE));
      then(venueCredit).shouldHaveNoInteractions();
    }

    @Test
    void shouldRequestTheSweepWhenVenueServiceAnswersWithinTheBound() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(UNAVAILABLE, UNAVAILABLE)
        .willReturn(new ResultWait(SWEEP_REFERENCE, SWEEP_TIMEOUT));
      screenTheDepositClear();
      settled(FAILED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(sweepRequests()).isEqualTo(3);
      then(sweep).should().applySweep(EXCHANGE_ID, FAILED);
      assertThat(sweepsUnrequested()).isZero();
    }

    @Test
    void shouldWaitForTheSweepResultWhenAnEarlierAttemptRequestedTheSweep() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(UNAVAILABLE);
      given(sweep.sweepUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE)))
        .willReturn(new ResultWait(SWEEP_REFERENCE, SWEEP_TIMEOUT));
      screenTheDepositClear();
      settled(FAILED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(sweep).should().applySweep(EXCHANGE_ID, FAILED);
    }

    private void screenTheDepositClear() {
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
    }

    private long sweepRequests() {
      return invocationsOf("requestSweep");
    }

    private long sweepsUnrequested() {
      return invocationsOf("sweepUnrequested");
    }

    private long invocationsOf(String method) {
      return Mockito.mockingDetails(sweep).getInvocations().stream()
        .filter(invocation -> invocation.getMethod().getName().equals(method))
        .count();
    }

    // The cause the Workflow passes on: the message of the ApplicationFailure Temporal wraps the Activity's exception
    // in.
    private static String causeOf(RuntimeException exception) {
      return "message='" + exception.getMessage() + "', type='" + exception.getClass().getName()
        + "', nonRetryable=false";
    }
  }

  // Results that reach the Workflow before it asks for them are kept and applied once it waits for them.
  @Test
  void shouldApplyResultsThatArriveBeforeTheirWait() {
    // given
    given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
    start(now().plus(Duration.ofHours(24)));
    posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
    credited(CREDIT_REFERENCE);
    settled(COMPLETED);
    screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
    posted(POSTING_REFERENCE, PostingOutcome.POSTED);
    signal(seenDeposit(2));

    // when
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // then
    then(posting).should().applyPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.PROCEED);
    then(sweep).should().applySweep(EXCHANGE_ID, COMPLETED);
    then(venueCredit).should().applyVenueCredit(EXCHANGE_ID);
    then(sweepPosting).should().applySweepPosting(EXCHANGE_ID, PostingOutcome.POSTED);
  }

  private void posted(String reference, PostingOutcome outcome) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
      .depositPosted(new PostingSignal(reference, outcome));
  }

  private void settled(TransferSignal result) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).transferSettled(result);
  }

  private void credited(String reference) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).venueCredited(new CreditSignal(reference));
  }

  private void screened(String reference, ScreeningDecision decision) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
      .depositScreened(new ScreeningSignal(reference, decision));
  }

  private void dropped(String transferId) {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
      .depositDropped(new DepositDroppedSignal(transferId));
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

  private record Calls(long depositsRecorded, long dropsApplied) {
  }

  private record Statuses(WorkflowExecutionStatus before, WorkflowExecutionStatus after) {
  }
}
