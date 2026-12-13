package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSignal;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveReference;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostingReference;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundReference;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingReference;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundReference;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.venueCreditReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceClientException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceResponseException;
import com.cryptoswap.exchange.domain.exceptions.VenueServiceServerException;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import com.cryptoswap.exchange.domain.exchange.model.core.LaterDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.Recovery;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningStart;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.InOrder;
import org.mockito.Mockito;

class ExchangeWorkflowImplTest {

  private static final String TASK_QUEUE = "exchange-workflow-test";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final DepositSignalMapper MAPPER = Mappers.getMapper(DepositSignalMapper.class);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofDays(7);
  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final Duration COOLDOWN = Duration.ofDays(7);
  private static final Duration HOLDING_MOVE_DELAY = Duration.ofDays(7);

  private static final String POSTING_REFERENCE = postingReference(EXCHANGE_ID);
  private static final String REFUND_POSTING_REFERENCE = refundPostingReference(EXCHANGE_ID);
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

  private static final String REFUND_SCREENING = refundScreeningReference(EXCHANGE_ID, 1);
  private static final Duration REFUND_SCREENING_TIMEOUT = Duration.ofMinutes(30);

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private DepositActivities activities;
  private PostingActivities posting;
  private ScreeningActivities screening;
  private SweepActivities sweep;
  private VenueCreditActivities venueCredit;
  private SweepPostingActivities sweepPosting;
  private VenueOrderActivities venueOrders;
  private VenueOrderPostingActivities venueOrderPosting;
  private PayoutActivities payouts;
  private PayoutPostingActivities payoutPosting;
  private RefundActivities refunds;
  private RefundScreeningActivities refundScreening;
  private final AtomicReference<RefundReason> screenedFor = new AtomicReference<>();
  private final AtomicReference<ResultWait> returnScreened = new AtomicReference<>();
  private RefundPostingActivities refundPosting;
  private ApprovalActivities approvals;
  private CooldownActivities cooldown;
  private HoldingActivities holding;
  private HoldingPostingActivities holdingPosting;
  private RecoveryActivities recovery;
  private ReturnActivities returns;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    activities = mock(DepositActivities.class, withSettings().withoutAnnotations());
    posting = mock(PostingActivities.class, withSettings().withoutAnnotations());
    screening = mock(ScreeningActivities.class, withSettings().withoutAnnotations());
    given(posting.requestPosting(EXCHANGE_ID)).willReturn(new ResultWait(POSTING_REFERENCE, POSTING_TIMEOUT));
    given(activities.recordLaterDeposit(eq(EXCHANGE_ID), any())).willReturn(new LaterDeposit(true));
    given(screening.requestScreening(EXCHANGE_ID)).willReturn(new ResultWait(SCREENING_REFERENCE, SCREENING_TIMEOUT));
    sweep = mock(SweepActivities.class, withSettings().withoutAnnotations());
    venueCredit = mock(VenueCreditActivities.class, withSettings().withoutAnnotations());
    sweepPosting = mock(SweepPostingActivities.class, withSettings().withoutAnnotations());
    venueOrders = mock(VenueOrderActivities.class, withSettings().withoutAnnotations());
    venueOrderPosting = mock(VenueOrderPostingActivities.class, withSettings().withoutAnnotations());
    payouts = mock(PayoutActivities.class, withSettings().withoutAnnotations());
    payoutPosting = mock(PayoutPostingActivities.class, withSettings().withoutAnnotations());
    refunds = mock(RefundActivities.class, withSettings().withoutAnnotations());
    refundPosting = mock(RefundPostingActivities.class, withSettings().withoutAnnotations());
    refundScreening = mock(RefundScreeningActivities.class, withSettings().withoutAnnotations());
    screenEveryRefundAddressClear();
    approvals = mock(ApprovalActivities.class, withSettings().withoutAnnotations());
    cooldown = mock(CooldownActivities.class, withSettings().withoutAnnotations());
    holding = mock(HoldingActivities.class, withSettings().withoutAnnotations());
    holdingPosting = mock(HoldingPostingActivities.class, withSettings().withoutAnnotations());
    recovery = mock(RecoveryActivities.class, withSettings().withoutAnnotations());
    returns = mock(ReturnActivities.class, withSettings().withoutAnnotations());
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.WITHIN_LIMITS));
    given(sweep.requestSweep(EXCHANGE_ID)).willReturn(new ResultWait(SWEEP_REFERENCE, SWEEP_TIMEOUT));
    given(venueCredit.requestVenueCredit(EXCHANGE_ID)).willReturn(new ResultWait(CREDIT_REFERENCE, CREDIT_TIMEOUT));
    given(sweepPosting.requestSweepPosting(EXCHANGE_ID)).willReturn(new ResultWait(SWEEP_POSTING_REFERENCE,
      POSTING_TIMEOUT));
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities, posting, screening, sweep, venueCredit, sweepPosting,
      venueOrders, venueOrderPosting, payouts, payoutPosting, refunds, refundPosting, refundScreening, approvals,
      cooldown, holding, holdingPosting, recovery, returns);
    environment.start();
    client = environment.getWorkflowClient();
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  private void screenEveryRefundAddressClear() {
    willAnswer(invocation -> {
      screenedFor.set(invocation.getArgument(1));
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
        .addressScreened(new AddressScreeningSignal(REFUND_SCREENING, ScreeningDecision.PROCEED));
      return RefundScreeningStart.screening(new ResultWait(REFUND_SCREENING, REFUND_SCREENING_TIMEOUT));
    }).given(refundScreening).requestRefundScreening(eq(EXCHANGE_ID), any());
    willAnswer(invocation -> {
      var wait = returns.requestVenueReturn(EXCHANGE_ID);
      if (wait == null) {
        return RefundScreeningStart.none();
      }
      returnScreened.set(wait);
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
        .addressScreened(new AddressScreeningSignal(REFUND_SCREENING, ScreeningDecision.PROCEED));
      return RefundScreeningStart.screening(new ResultWait(REFUND_SCREENING, REFUND_SCREENING_TIMEOUT));
    }).given(refundScreening).requestVenueReturnScreening(EXCHANGE_ID);
    willAnswer(invocation -> {
      if (returnScreened.get() != null) {
        return RefundScreeningEnd.refundRequested(returnScreened.get());
      }
      var wait = refunds.requestRefund(EXCHANGE_ID, screenedFor.get());
      return wait == null ? RefundScreeningEnd.unavailable() : RefundScreeningEnd.refundRequested(wait);
    }).given(refundScreening).applyRefundScreening(EXCHANGE_ID, REFUND_SCREENING, ScreeningDecision.PROCEED);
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
    void shouldStartTheCooldownWithTheExchangeExpiredWhenTheWindowEnds() {
      // given
      var deadline = now().plus(Duration.ofHours(24));
      given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN));
      start(deadline);

      // when
      environment.sleep(Duration.ofHours(24).plus(LATE_DEPOSIT_WINDOW).plusSeconds(1));

      // then
      assertThat(new Ending(status(), expiries(), depositsRecorded(), cooldownsStarted()))
        .isEqualTo(new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 1, 0, 1));
    }

    @Test
    void shouldReleaseTheAddressOfTheExpiredExchangeWhenTheCooldownEndsAndComplete() {
      // given
      var deadline = now().plus(Duration.ofHours(24));
      given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN));
      start(deadline);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(cooldown).should().releaseAddress(EXCHANGE_ID);
      then(cooldown).should(never()).holdAddress(EXCHANGE_ID, SOME_TRANSFER_ID);
    }

    @Test
    void shouldKeepTheAddressForADepositAfterTheWindowEndedWithoutRecordingIt() {
      // given
      var deadline = now().plus(Duration.ofHours(24));
      given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN));
      start(deadline);
      environment.sleep(Duration.ofHours(24).plus(LATE_DEPOSIT_WINDOW).plusDays(1));
      signal(seenDeposit(0));

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(cooldown).should().holdAddress(EXCHANGE_ID, SOME_TRANSFER_ID);
      then(cooldown).should(never()).releaseAddress(EXCHANGE_ID);
      assertThat(depositsRecorded()).isZero();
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
      awaitTheHold(ScreeningDecision.HOLD);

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
      awaitTheHold(ScreeningDecision.HOLD);

      // then
      then(activities).should().recordDeposit(EXCHANGE_ID, depositSignal(1));
      then(activities).should().recordDeposit(EXCHANGE_ID, depositSignal(2));
      then(activities).shouldHaveNoMoreInteractions();
    }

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

    @Test
    void shouldStillStartTheCooldownWhenTheWindowEndsAfterALateDepositChangedNothing() {
      // given
      var other = new SeenDeposit(OTHER_TRANSFER_ID, "a1b2", seenDeposit(0).amount(), 0);
      var deadline = now().plus(Duration.ofHours(24));
      given(activities.recordDeposit(EXCHANGE_ID, MAPPER.toSignal(other))).willReturn(DepositProgress.WAITING);
      given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN));
      start(deadline);
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(1)));
      signal(other);
      environment.sleep(Duration.ofDays(5).plusHours(23));
      var beforeWindowEnds = new Ending(status(), expiries(), depositsRecorded(), cooldownsStarted());

      // when
      environment.sleep(Duration.ofHours(1).plusSeconds(1));

      // then
      assertThat(List.of(beforeWindowEnds, new Ending(status(), expiries(), depositsRecorded(), cooldownsStarted())))
        .containsExactly(
          new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 1, 1, 0),
          new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED, 1, 1, 1));
    }

    @Test
    void shouldKeepTheAddressForALateTransferTheExpiredExchangeDidNotTake() {
      // given
      var other = new SeenDeposit(OTHER_TRANSFER_ID, "a1b2", seenDeposit(0).amount(), 0);
      var deadline = now().plus(Duration.ofHours(24));
      given(activities.recordDeposit(EXCHANGE_ID, MAPPER.toSignal(other))).willReturn(DepositProgress.WAITING);
      given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN));
      start(deadline);
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(1)));
      signal(other);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(cooldown).should().holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
      then(cooldown).should(never()).releaseAddress(EXCHANGE_ID);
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
    void shouldExpireTheExchangeAgainAndStartTheCooldownWhenTheWindowEndsAfterALateDepositIsDropped() {
      // given
      var deadline = now().plus(Duration.ofHours(24));
      given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN));
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.dropDeposit(EXCHANGE_ID, SOME_TRANSFER_ID)).willReturn(DepositProgress.WAITING);
      start(deadline);
      environment.sleep(Duration.ofHours(24).plus(Duration.ofDays(3)));
      signal(seenDeposit(0));
      environment.sleep(Duration.ofDays(1));
      dropped(SOME_TRANSFER_ID);
      environment.sleep(Duration.ofDays(2).plusHours(23));
      var beforeWindowEnds = new Ending(status(), expiries(), depositsRecorded(), cooldownsStarted());

      // when
      environment.sleep(Duration.ofHours(1).plusSeconds(1));

      // then
      assertThat(List.of(beforeWindowEnds, new Ending(status(), expiries(), depositsRecorded(), cooldownsStarted())))
        .containsExactly(
          new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 2, 1, 0),
          new Ending(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 2, 1, 1));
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
      awaitTheHold(ScreeningDecision.HOLD);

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
      awaitTheHold(ScreeningDecision.HOLD);

      // then
      then(posting).should(inOrder).applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
      then(screening).should(inOrder).requestScreening(EXCHANGE_ID);
      then(posting).should(never()).postingTimedOut(EXCHANGE_ID);
    }

    @Test
    void shouldApplyARefusedPostingAndWaitForAnOperatorWithoutScreening() {
      // given
      posted(POSTING_REFERENCE, PostingOutcome.REFUSED);

      // when
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(posting).should()
        .applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.REFUSED));

      // then
      environment.sleep(Duration.ofMinutes(1));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(screening).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyARedeliveredResultOnce() {
      // given
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

      // when
      awaitTheHold(ScreeningDecision.HOLD);

      // then
      then(posting).should().requestPosting(EXCHANGE_ID);
      then(posting).should().applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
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
      then(posting).should(never()).applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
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
      awaitTheHold(ScreeningDecision.HOLD);

      // then
      then(posting).should(inOrder).postingTimedOut(EXCHANGE_ID);
      then(posting).should(inOrder).applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
      then(recovery).shouldHaveNoInteractions();
    }

    @Nested
    class WhenTheDepositPostingStops {

      private static final String SECOND_ATTEMPT = POSTING_REFERENCE + ":2";

      @Test
      void shouldPostUnderTheSecondReferenceOnARetryAfterARefusal() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SECOND_ATTEMPT, POSTING_TIMEOUT), 0));
        posted(POSTING_REFERENCE, PostingOutcome.REFUSED);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(posting).should()
          .applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.REFUSED));
        orderRecovery();
        posted(SECOND_ATTEMPT, PostingOutcome.POSTED);
        screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

        // when
        awaitTheHold(ScreeningDecision.HOLD);

        // then
        then(posting).should().applyPosting(EXCHANGE_ID, SECOND_ATTEMPT, PostingOutcome.POSTED);
      }

      @Test
      void shouldWaitAgainForTheSameReferenceOnARetryAfterATimeout() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(POSTING_REFERENCE, POSTING_TIMEOUT), 0));
        environment.sleep(POSTING_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(posting).should().postingTimedOut(EXCHANGE_ID));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(recovery).should()
          .carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED));
        posted(POSTING_REFERENCE, PostingOutcome.POSTED);
        screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

        // when
        awaitTheHold(ScreeningDecision.HOLD);

        // then
        then(posting).should().applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
      }

      @Test
      void shouldApplyALateResultSentBesideAnOrderOnce() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(POSTING_REFERENCE, POSTING_TIMEOUT), 0));
        environment.sleep(POSTING_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(posting).should().postingTimedOut(EXCHANGE_ID));
        orderRecovery();
        posted(POSTING_REFERENCE, PostingOutcome.POSTED);
        screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

        // when
        awaitTheHold(ScreeningDecision.HOLD);

        // then
        then(posting).should().applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
      }

      @Test
      void shouldWaitForTheNextOrderWhenNoneIsOpen() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED)).willReturn(Recovery.none(),
          Recovery.retried(new ResultWait(SECOND_ATTEMPT, POSTING_TIMEOUT), 0));
        posted(POSTING_REFERENCE, PostingOutcome.REFUSED);
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(recovery).should()
          .carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED));
        orderRecovery();
        posted(SECOND_ATTEMPT, PostingOutcome.POSTED);
        screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

        // when
        awaitTheHold(ScreeningDecision.HOLD);

        // then
        then(recovery).should(times(2)).carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED);
      }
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
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(screening).should().requestScreening(EXCHANGE_ID));
    }

    @ParameterizedTest
    @EnumSource(value = ScreeningDecision.class, names = {"HOLD", "REFUSE"})
    void shouldApplyAHoldOrRefusalForItsReferenceAndWaitForTheReview(ScreeningDecision decision) {
      // given
      screened(SCREENING_REFERENCE, decision);

      // when
      awaitTheHold(decision);

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(screening).should().applyScreening(EXCHANGE_ID, decision);
      then(screening).should(never()).screeningTimedOut(EXCHANGE_ID);
      then(sweep).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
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
      awaitTheHold(ScreeningDecision.HOLD);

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
      awaitTheHold(ScreeningDecision.HOLD);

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
      awaitTheHold(ScreeningDecision.HOLD);

      // then
      then(screening).should(inOrder).screeningTimedOut(EXCHANGE_ID);
      then(screening).should(inOrder).applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
      then(recovery).shouldHaveNoInteractions();
    }

    @Nested
    class WhenTheScreeningStops {

      @BeforeEach
      void timeOut() {
        environment.sleep(SCREENING_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(screening).should().screeningTimedOut(EXCHANGE_ID));
      }

      @Test
      void shouldWaitAgainForTheDecisionOnARetry() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SCREENING_REFERENCE, SCREENING_TIMEOUT), 0));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(recovery).should()
          .carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED));
        screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);

        // when
        await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));

        // then
        then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.PROCEED);
      }

      @Test
      void shouldApplyALateDecisionSentBesideAnOrderOnce() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SCREENING_REFERENCE, SCREENING_TIMEOUT), 0));
        orderRecovery();
        screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

        // when
        awaitTheHold(ScreeningDecision.HOLD);

        // then
        then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
        then(screening).should().requestScreening(EXCHANGE_ID);
      }

      @Test
      void shouldTimeOutAgainWhenARetryIsAnsweredLate() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SCREENING_REFERENCE, SCREENING_TIMEOUT), 0));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(recovery).should()
          .carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED));

        // when
        environment.sleep(SCREENING_TIMEOUT.plusMinutes(1));

        // then
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(screening).should(times(2)).screeningTimedOut(EXCHANGE_ID));
      }

      @Test
      void shouldWaitForTheNextOrderWhenNoneIsOpen() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED)).willReturn(Recovery.none(),
          Recovery.retried(new ResultWait(SCREENING_REFERENCE, SCREENING_TIMEOUT), 0));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(recovery).should()
          .carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(recovery).should(times(2))
          .carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED));
        screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);

        // when
        awaitTheHold(ScreeningDecision.HOLD);

        // then
        then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
      }
    }
  }

  @Nested
  class WhenHeld {

    private static final String REFUND = refundReference(EXCHANGE_ID);
    private static final String REFUND_POSTING = refundPostingReference(EXCHANGE_ID);
    private static final ResultWait REFUND_WAIT = new ResultWait(REFUND, Duration.ofHours(2));
    private static final TransferSignal REFUNDED = new TransferSignal(REFUND, TransferOutcome.COMPLETED,
      SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());

    @BeforeEach
    void confirmAndPostTheDeposit() {
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(REFUND_POSTING,
        POSTING_TIMEOUT));
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(screening).should().requestScreening(EXCHANGE_ID));
    }

    @Test
    void shouldGoOnToTheSweepOnceTheDepositIsReleased() {
      // given
      given(screening.reviewOutcome(EXCHANGE_ID)).willReturn(ReviewOutcome.RELEASE);
      hold();
      InOrder inOrder = Mockito.inOrder(screening, sweep);

      // when
      reviewDecided();

      // then
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));
      then(screening).should(inOrder).applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD);
      then(screening).should(inOrder).reviewOutcome(EXCHANGE_ID);
      then(sweep).should(inOrder).checkAmountReceived(EXCHANGE_ID);
      then(sweep).should(inOrder).requestSweep(EXCHANGE_ID);
      then(refunds).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefundAReleasedDepositOutsideTheLimits() {
      // given
      given(screening.reviewOutcome(EXCHANGE_ID)).willReturn(ReviewOutcome.RELEASE);
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
      hold();

      // when
      reviewDecided();

      // then
      await().atMost(PATIENCE).untilAsserted(
        () -> then(refunds).should().requestRefund(EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS));
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
    }

    @Test
    void shouldRefundARefusedDepositToTheAddressOnFileThenCoolDown() {
      // given
      endTheCooldownAtOnce();
      given(screening.reviewOutcome(EXCHANGE_ID)).willReturn(ReviewOutcome.REFUND);
      given(refunds.requestRefund(EXCHANGE_ID, RefundReason.REVIEW_REFUSED)).willReturn(REFUND_WAIT);
      hold();
      reviewDecided();
      await().atMost(PATIENCE).untilAsserted(
        () -> then(refunds).should().requestRefund(EXCHANGE_ID, RefundReason.REVIEW_REFUSED));
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(refunds, refundPosting, cooldown);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should(inOrder).requestRefund(EXCHANGE_ID, RefundReason.REVIEW_REFUSED);
      then(refunds).should(inOrder).applyRefund(EXCHANGE_ID, REFUNDED);
      then(refundPosting).should(inOrder).applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE,
        PostingOutcome.POSTED);
      then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
      then(sweep).shouldHaveNoInteractions();
    }

    @Test
    void shouldWaitInRefundPendingForAnAddressWhenNoneIsOnFile() {
      // given
      given(screening.reviewOutcome(EXCHANGE_ID)).willReturn(ReviewOutcome.REFUND);
      given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willReturn(now().plus(HOLDING_MOVE_DELAY));
      hold();
      reviewDecided();
      await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));

      // when
      environment.sleep(HOLDING_MOVE_DELAY.minusHours(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(1);
      then(refunds).should().requestRefund(EXCHANGE_ID, RefundReason.REVIEW_REFUSED);
      then(holding).shouldHaveNoInteractions();
      then(sweep).shouldHaveNoInteractions();
    }

    @Test
    void shouldCompleteWhenThereIsNothingToRefund() {
      // given
      given(screening.reviewOutcome(EXCHANGE_ID)).willReturn(ReviewOutcome.REFUND);
      hold();
      reviewDecided();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should().requestRefund(EXCHANGE_ID, RefundReason.REVIEW_REFUSED);
      then(refundPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
      then(sweep).shouldHaveNoInteractions();
    }

    @Test
    void shouldKeepWaitingForTheReviewForDays() {
      // given
      hold();

      // when
      environment.sleep(Duration.ofDays(30));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(screening).should(never()).reviewOutcome(EXCHANGE_ID);
      then(sweep).shouldHaveNoInteractions();
      then(refunds).shouldHaveNoInteractions();
    }

    @Test
    void shouldTakeADecisionSignalledBeforeTheHoldIsApplied() {
      // given
      given(screening.reviewOutcome(EXCHANGE_ID)).willReturn(ReviewOutcome.RELEASE);
      reviewDecided();

      // when
      hold();

      // then
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));
    }

    @Test
    void shouldReadTheOutcomeOnceWhenTheDecisionIsSignalledTwice() {
      // given
      given(screening.reviewOutcome(EXCHANGE_ID)).willReturn(ReviewOutcome.RELEASE);
      hold();

      // when
      reviewDecided();
      reviewDecided();

      // then
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));
      assertThat(invocationsOf(screening, "reviewOutcome")).isEqualTo(1);
    }

    private void hold() {
      screened(SCREENING_REFERENCE, ScreeningDecision.HOLD);
      awaitTheHold(ScreeningDecision.HOLD);
    }

    private void reviewDecided() {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).reviewDecided();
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
      awaitTheFirstOrder();

      // then
      then(sweep).should(inOrder).applySweep(EXCHANGE_ID, COMPLETED);
      then(venueCredit).should(inOrder).requestVenueCredit(EXCHANGE_ID);
      then(venueCredit).should(inOrder).applyVenueCredit(EXCHANGE_ID);
      then(sweepPosting).should(inOrder).requestSweepPosting(EXCHANGE_ID);
      then(sweepPosting).should(inOrder).applySweepPosting(EXCHANGE_ID, SWEEP_POSTING_REFERENCE,
        PostingOutcome.POSTED);
    }

    @Test
    void shouldApplyAFailedSweepAndAskForNoCredit() {
      // given
      settled(FAILED);

      // when
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, FAILED));

      // then
      environment.sleep(Duration.ofMinutes(1));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(venueCredit).shouldHaveNoInteractions();
      then(sweepPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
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
      awaitTheFirstOrder();

      // then
      then(sweep).should().checkAmountReceived(EXCHANGE_ID);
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
      awaitTheFirstOrder();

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
      awaitTheFirstOrder();

      // then
      then(venueCredit).should(inOrder).venueCreditTimedOut(EXCHANGE_ID);
      then(venueCredit).should(inOrder).applyVenueCredit(EXCHANGE_ID);
    }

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
      then(sweepPosting).should(never()).applySweepPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
    }

    @Test
    void shouldStopForAnOperatorOnARefusedSweepPosting() {
      // given
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweepPosting).should()
        .applySweepPosting(EXCHANGE_ID, SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(venueOrders).shouldHaveNoInteractions();
      then(recovery).shouldHaveNoInteractions();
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

    @Nested
    class WhenTheSweepStops {

      private static final String SECOND_ATTEMPT = SWEEP_REFERENCE + ":2";
      private static final TransferSignal SECOND_COMPLETED = new TransferSignal(SECOND_ATTEMPT,
        TransferOutcome.COMPLETED, SOME_SWEEP_HASH, SOME_SWEEP_FEE.value(), SOME_SWEEP_FEE.asset());

      @Test
      void shouldSweepUnderTheSecondReferenceOnARetryAfterAFailure() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SECOND_ATTEMPT, SWEEP_TIMEOUT), 0));
        settled(FAILED);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, FAILED));
        orderRecovery();
        settled(SECOND_COMPLETED);
        credited(CREDIT_REFERENCE);
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(sweep).should().applySweep(EXCHANGE_ID, SECOND_COMPLETED);
      }

      @Test
      void shouldWaitAgainForTheSameReferenceOnARetryAfterATimeout() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SWEEP_REFERENCE, SWEEP_TIMEOUT), 0));
        environment.sleep(SWEEP_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweep).should().sweepTimedOut(EXCHANGE_ID));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED));
        settled(COMPLETED);
        credited(CREDIT_REFERENCE);
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(sweep).should().applySweep(EXCHANGE_ID, COMPLETED);
      }

      @Test
      void shouldApplyALateResultSentBesideAnOrderOnce() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SWEEP_REFERENCE, SWEEP_TIMEOUT), 0));
        environment.sleep(SWEEP_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweep).should().sweepTimedOut(EXCHANGE_ID));
        orderRecovery();
        settled(COMPLETED);
        credited(CREDIT_REFERENCE);
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(sweep).should().applySweep(EXCHANGE_ID, COMPLETED);
      }

      @Test
      void shouldRefundTheDepositAndCoolDownOnARefundOrder() {
        // given
        var refund = refundReference(EXCHANGE_ID);
        var refunded = new TransferSignal(refund, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
          SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
        endTheCooldownAtOnce();
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.refunding());
        given(refunds.requestRefund(EXCHANGE_ID, RefundReason.EXCHANGE_FAILED)).willReturn(new ResultWait(refund,
          SWEEP_TIMEOUT));
        given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(REFUND_POSTING_REFERENCE,
          POSTING_TIMEOUT));
        settled(FAILED);
        orderRecovery();
        settled(refunded);
        posted(REFUND_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(refunds).should().applyRefund(EXCHANGE_ID, refunded);
        then(cooldown).should().releaseAddress(EXCHANGE_ID);
        then(venueCredit).shouldHaveNoInteractions();
      }
    }

    @Nested
    class WhenTheVenueCreditStops {

      @Test
      void shouldWatchAgainOnARetryAndGoOnOnceCredited() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_CREDIT_FAILED)).willReturn(Recovery.retried(
          new ResultWait(CREDIT_REFERENCE, CREDIT_TIMEOUT), 0));
        settled(COMPLETED);
        environment.sleep(CREDIT_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(venueCredit).should().venueCreditTimedOut(EXCHANGE_ID));
        orderRecovery();
        credited(CREDIT_REFERENCE);
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(venueCredit).should().applyVenueCredit(EXCHANGE_ID);
      }
    }

    @Nested
    class WhenTheSweepPostingStops {

      private static final String SECOND_ATTEMPT = SWEEP_POSTING_REFERENCE + ":2";

      @BeforeEach
      void credit() {
        settled(COMPLETED);
        credited(CREDIT_REFERENCE);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(sweepPosting).should().requestSweepPosting(EXCHANGE_ID));
      }

      @Test
      void shouldPostUnderTheSecondReferenceOnARetryAfterARefusal() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SECOND_ATTEMPT, POSTING_TIMEOUT), 0));
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweepPosting).should()
          .applySweepPosting(EXCHANGE_ID, SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED));
        orderRecovery();
        posted(SECOND_ATTEMPT, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(sweepPosting).should().applySweepPosting(EXCHANGE_ID, SECOND_ATTEMPT, PostingOutcome.POSTED);
      }

      @Test
      void shouldApplyALateResultWithNoOrder() {
        // given
        environment.sleep(POSTING_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(sweepPosting).should().sweepPostingTimedOut(EXCHANGE_ID));
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(recovery).shouldHaveNoInteractions();
      }

      @Test
      void shouldWaitAgainForTheSameReferenceOnARetryAfterATimeout() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SWEEP_POSTING_REFERENCE, POSTING_TIMEOUT), 0));
        environment.sleep(POSTING_TIMEOUT.plusMinutes(1));
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(sweepPosting).should().sweepPostingTimedOut(EXCHANGE_ID));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED));
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(sweepPosting).should().applySweepPosting(EXCHANGE_ID, SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
      }

      @Test
      void shouldWaitForTheNextOrderWhenNoneIsOpen() {
        // given
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED)).willReturn(Recovery.none(),
          Recovery.retried(new ResultWait(SECOND_ATTEMPT, POSTING_TIMEOUT), 0));
        posted(SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED);
        orderRecovery();
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED));
        orderRecovery();
        posted(SECOND_ATTEMPT, PostingOutcome.POSTED);

        // when
        awaitTheFirstOrder();

        // then
        then(recovery).should(times(2)).carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED);
      }
    }
  }

  @Nested
  class WhenConverting {

    private static final String FIRST_ORDER = venueOrderReference(EXCHANGE_ID, 1);
    private static final String SECOND_ORDER = venueOrderReference(EXCHANGE_ID, 2);
    private static final String FIRST_ORDER_POSTING = venueOrderPostingReference(EXCHANGE_ID, 1);
    private static final String SECOND_ORDER_POSTING = venueOrderPostingReference(EXCHANGE_ID, 2);
    private static final Duration ORDER_TIMEOUT = Duration.ofMinutes(30);
    private static final VenueOrderSignal FIRST_PART_FILLED = new VenueOrderSignal(FIRST_ORDER,
      VenueOrderOutcome.COMPLETED, "12569099453", Asset.BTC, new BigDecimal("0.3"), new BigDecimal("0.2"),
      new BigDecimal("0.19"), Asset.ETH, new BigDecimal("4.8"), new BigDecimal("0.0048"), null);
    private static final VenueOrderSignal FIRST_FAILED = new VenueOrderSignal(FIRST_ORDER, VenueOrderOutcome.FAILED,
      null, null, null, null, null, null, null, null, "refused");
    private static final VenueOrderSignal SECOND_FILLED = new VenueOrderSignal(SECOND_ORDER,
      VenueOrderOutcome.COMPLETED, "12569099454", Asset.BTC, new BigDecimal("0.19"), new BigDecimal("0"),
      new BigDecimal("0"), Asset.ETH, new BigDecimal("3.04"), new BigDecimal("0.00304"), null);

    @BeforeEach
    void recordTheSweep() {
      given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(FIRST_ORDER, ORDER_TIMEOUT));
      given(venueOrders.requestVenueOrder(EXCHANGE_ID, 2)).willReturn(new ResultWait(SECOND_ORDER, ORDER_TIMEOUT));
      given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 1)).willReturn(new ResultWait(
        FIRST_ORDER_POSTING, POSTING_TIMEOUT));
      given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 2)).willReturn(new ResultWait(
        SECOND_ORDER_POSTING, POSTING_TIMEOUT));
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 1));
    }

    @Test
    void shouldRepriceAPartFillOnceItsPostingIsRecordedAndEndWhenNothingIsLeft() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(
        ConversionStep.POST_THEN_REPRICE);
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 2, SECOND_FILLED)).willReturn(ConversionStep.POST_THEN_END);
      orderSettled(FIRST_PART_FILLED);
      posted(FIRST_ORDER_POSTING, PostingOutcome.POSTED);
      orderSettled(SECOND_FILLED);
      posted(SECOND_ORDER_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(venueOrders, venueOrderPosting);

      // when
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));

      // then
      then(venueOrders).should(inOrder).applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED);
      then(venueOrderPosting).should(inOrder).requestVenueOrderPosting(EXCHANGE_ID, 1);
      then(venueOrderPosting).should(inOrder).applyVenueOrderPosting(EXCHANGE_ID, 1, FIRST_ORDER_POSTING,
        PostingOutcome.POSTED);
      then(venueOrders).should(inOrder).requestVenueOrder(EXCHANGE_ID, 2);
      then(venueOrders).should(inOrder).applyVenueOrder(EXCHANGE_ID, 2, SECOND_FILLED);
      then(venueOrderPosting).should(inOrder).requestVenueOrderPosting(EXCHANGE_ID, 2);
      then(venueOrderPosting).should(inOrder).applyVenueOrderPosting(EXCHANGE_ID, 2, SECOND_ORDER_POSTING,
        PostingOutcome.POSTED);
      then(venueOrders).should(never()).requestVenueOrder(EXCHANGE_ID, 3);
    }

    @Test
    void shouldRequestTheNextOrderAtOnceWhenAnOrderHasNothingToRecord() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.REPRICE);
      orderSettled(FIRST_PART_FILLED);

      // when
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 2));

      // then
      then(venueOrderPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorOnAFailedOrder() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_FAILED)).willReturn(ConversionStep.STOP);
      orderSettled(FIRST_FAILED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, FIRST_FAILED));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(venueOrderPosting).shouldHaveNoInteractions();
      then(venueOrders).should(never()).requestVenueOrder(EXCHANGE_ID, 2);
      then(recovery).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorOnARefusedPosting() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(
        ConversionStep.POST_THEN_REPRICE);
      orderSettled(FIRST_PART_FILLED);
      posted(FIRST_ORDER_POSTING, PostingOutcome.REFUSED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(venueOrderPosting).should()
        .applyVenueOrderPosting(EXCHANGE_ID, 1, FIRST_ORDER_POSTING, PostingOutcome.REFUSED));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(venueOrders).should(never()).requestVenueOrder(EXCHANGE_ID, 2);
    }

    @Test
    void shouldStopForAnOperatorWhenTheCapStopsTheNextOrder() {
      // given
      given(venueOrders.requestVenueOrder(EXCHANGE_ID, 2)).willReturn(null);
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.REPRICE);
      orderSettled(FIRST_PART_FILLED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 2));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(venueOrders).should(never()).applyVenueOrder(EXCHANGE_ID, 2, SECOND_FILLED);
      then(recovery).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorWhenThePayoutCannotBeRequested() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.POST_THEN_END);
      given(payouts.requestPayout(EXCHANGE_ID)).willReturn(null);
      orderSettled(FIRST_PART_FILLED);
      posted(FIRST_ORDER_POSTING, PostingOutcome.POSTED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(payouts).shouldHaveNoMoreInteractions();
      then(payoutPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldSellBackWhenAReturnIsOrderedForAPayoutThatCouldNotBeRequested() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.POST_THEN_END);
      given(payouts.requestPayout(EXCHANGE_ID)).willReturn(null);
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(Recovery.returning());
      given(returns.requestSellBack(EXCHANGE_ID)).willReturn(new ResultWait(SECOND_ORDER, ORDER_TIMEOUT));
      orderSettled(FIRST_PART_FILLED);
      posted(FIRST_ORDER_POSTING, PostingOutcome.POSTED);
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));

      // when
      orderRecovery();

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(returns).should().requestSellBack(EXCHANGE_ID));
      then(payouts).shouldHaveNoMoreInteractions();
    }

    @Test
    void shouldStopForAnOperatorAndApplyACompletedResultThatArrivesAfterTheTimeout() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.REPRICE);
      environment.sleep(ORDER_TIMEOUT.plusMinutes(1));
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().venueOrderTimedOut(EXCHANGE_ID, 1));

      // when
      orderSettled(FIRST_PART_FILLED);

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 2));
    }

    @Test
    void shouldApplyAFailedResultThatArrivesAfterTheTimeoutAndKeepWaiting() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_FAILED)).willReturn(ConversionStep.STOP);
      environment.sleep(ORDER_TIMEOUT.plusMinutes(1));
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().venueOrderTimedOut(EXCHANGE_ID, 1));

      // when
      orderSettled(FIRST_FAILED);

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, FIRST_FAILED));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldNotTakeAnEarlierOrdersResultForTheNextOrders() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.REPRICE);
      orderSettled(FIRST_PART_FILLED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 2));
      orderSettled(FIRST_PART_FILLED);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED);
      then(venueOrders).should(never()).applyVenueOrder(EXCHANGE_ID, 2, FIRST_PART_FILLED);
    }

    @Test
    void shouldRequestTheNextOrderOnARetryOfAFailedOrder() {
      // given
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_FAILED)).willReturn(ConversionStep.STOP);
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 2, SECOND_FILLED)).willReturn(ConversionStep.POST_THEN_END);
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.retried(
        new ResultWait(SECOND_ORDER, ORDER_TIMEOUT), 2));
      orderSettled(FIRST_FAILED);
      orderRecovery();
      orderSettled(SECOND_FILLED);
      posted(SECOND_ORDER_POSTING, PostingOutcome.POSTED);

      // when
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));

      // then
      then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 2, SECOND_FILLED);
      then(venueOrders).should(never()).requestVenueOrder(EXCHANGE_ID, 2);
    }

    @Test
    void shouldPlaceOneMoreOrderOnARetryAtTheCap() {
      // given
      given(venueOrders.requestVenueOrder(EXCHANGE_ID, 2)).willReturn(null);
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.REPRICE);
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 2, SECOND_FILLED)).willReturn(ConversionStep.END);
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.retried(
        new ResultWait(SECOND_ORDER, ORDER_TIMEOUT), 2));
      orderSettled(FIRST_PART_FILLED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 2));
      orderRecovery();
      orderSettled(SECOND_FILLED);

      // when
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));

      // then
      then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 2, SECOND_FILLED);
    }

    @Test
    void shouldPostUnderTheSecondReferenceOnARetryOfARefusedOrderPosting() {
      // given
      var secondAttempt = FIRST_ORDER_POSTING + ":2";
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(ConversionStep.POST_THEN_END);
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_POSTING_FAILED)).willReturn(Recovery.retried(
        new ResultWait(secondAttempt, POSTING_TIMEOUT), 1));
      orderSettled(FIRST_PART_FILLED);
      posted(FIRST_ORDER_POSTING, PostingOutcome.REFUSED);
      orderRecovery();
      posted(secondAttempt, PostingOutcome.POSTED);

      // when
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));

      // then
      then(venueOrderPosting).should().applyVenueOrderPosting(EXCHANGE_ID, 1, secondAttempt, PostingOutcome.POSTED);
    }

    @Nested
    class WhenReturningAPartConvertedDeposit {

      private static final String SELL_BACK = venueOrderReference(EXCHANGE_ID, 3);
      private static final String SELL_BACK_POSTING = venueOrderPostingReference(EXCHANGE_ID, 3);
      private static final String SHORTFALL = EXCHANGE_ID + ":VENUE_RETURN_SHORTFALL";
      private static final String RETURN = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
      private static final String RETURN_POSTING = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
      private static final VenueOrderSignal SECOND_FAILED = new VenueOrderSignal(SECOND_ORDER,
        VenueOrderOutcome.FAILED, null, null, null, null, null, null, null, null, "refused");
      private static final VenueOrderSignal SOLD_BACK = new VenueOrderSignal(SELL_BACK, VenueOrderOutcome.COMPLETED,
        "12569099455", Asset.ETH, new BigDecimal("4.7952"), new BigDecimal("0"), new BigDecimal("0"), Asset.BTC,
        new BigDecimal("0.29"), new BigDecimal("0.00029"), null);
      private static final PayoutSignal RETURNED = new PayoutSignal(RETURN, PayoutOutcome.COMPLETED, Asset.BTC,
        new BigDecimal("0.5"), "b6ae22b3aa844210a7041aee7589627c", "0x9c8f", new BigDecimal("0.00002"), null);

      @BeforeEach
      void sellPartOfTheDeposit() {
        given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_PART_FILLED)).willReturn(
          ConversionStep.POST_THEN_REPRICE);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.sellingBack());
        given(returns.requestSellBack(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK, ORDER_TIMEOUT));
        given(returns.applySellBack(EXCHANGE_ID, SOLD_BACK)).willReturn(ConversionStep.POST_THEN_END);
        given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_POSTING,
          POSTING_TIMEOUT));
        given(returns.applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.POSTED))
          .willReturn(SellBackPostingEnd.SOLD_BACK);
        given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.shortfall(SHORTFALL));
        given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(new ResultWait(RETURN, Duration.ofHours(2)));
        given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
        given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(RETURN_POSTING,
          POSTING_TIMEOUT));
        endTheCooldownAtOnce();
        orderSettled(FIRST_PART_FILLED);
        posted(FIRST_ORDER_POSTING, PostingOutcome.POSTED);
      }

      @Test
      void shouldSellBackWriteOffTheShortfallThenReturnAfterARejectedOrder() {
        // given
        given(venueOrders.applyVenueOrder(EXCHANGE_ID, 2, SECOND_FAILED)).willReturn(ConversionStep.STOP);
        orderSettled(SECOND_FAILED);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 2, SECOND_FAILED));
        orderRecovery();
        returnTheDeposit();
        InOrder inOrder = Mockito.inOrder(returns, refundScreening, cooldown);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(inOrder).requestSellBack(EXCHANGE_ID);
        then(returns).should(inOrder).applySellBack(EXCHANGE_ID, SOLD_BACK);
        then(returns).should(inOrder).applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.POSTED);
        then(returns).should(inOrder).applyShortfall(EXCHANGE_ID, SHORTFALL, true);
        then(refundScreening).should(inOrder).requestVenueReturnScreening(EXCHANGE_ID);
        then(returns).should(inOrder).applyVenueReturn(EXCHANGE_ID, RETURNED);
        then(returns).should(inOrder).applyVenueReturnPosting(EXCHANGE_ID, PostingOutcome.POSTED);
        then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
      }

      @Test
      void shouldNotPayOutAPartConvertedDepositItReturns() {
        // given
        given(venueOrders.applyVenueOrder(EXCHANGE_ID, 2, SECOND_FAILED)).willReturn(ConversionStep.STOP);
        orderSettled(SECOND_FAILED);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 2, SECOND_FAILED));
        orderRecovery();
        returnTheDeposit();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(payouts).shouldHaveNoInteractions();
      }

      @Test
      void shouldSellBackWhenAReturnIsOrderedAtTheCap() {
        // given
        given(venueOrders.requestVenueOrder(EXCHANGE_ID, 2)).willReturn(null);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 2));

        // when
        orderRecovery();

        // then
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(returns).should().requestSellBack(EXCHANGE_ID));
        then(returns).should(never()).requestVenueReturn(EXCHANGE_ID);
      }

      private void returnTheDeposit() {
        orderSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).shortfallSettled(
          new ShortfallSignal(SHORTFALL, true));
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).payoutSettled(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);
      }
    }

    @Nested
    class WhenReturningFromTheVenue {

      private static final String RETURN = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
      private static final String RETURN_POSTING = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
      private static final Duration RETURN_TIMEOUT = Duration.ofHours(2);
      private static final PayoutSignal RETURNED = new PayoutSignal(RETURN, PayoutOutcome.COMPLETED, Asset.BTC,
        new BigDecimal("0.5"), "b6ae22b3aa844210a7041aee7589627c", "0x9c8f", new BigDecimal("0.00002"), null);
      private static final PayoutSignal NOT_RETURNED = new PayoutSignal(RETURN, PayoutOutcome.FAILED, Asset.BTC,
        new BigDecimal("0.5"), null, null, null, "refused");

      @BeforeEach
      void orderTheReturn() {
        given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_FAILED)).willReturn(ConversionStep.STOP);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.returning());
        given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(RETURN_POSTING,
          POSTING_TIMEOUT));
        endTheCooldownAtOnce();
        orderSettled(FIRST_FAILED);
      }

      @Test
      void shouldReturnThenPostTheReturnAndCoolDown() {
        // given
        given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(new ResultWait(RETURN, RETURN_TIMEOUT));
        given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
        orderRecovery();
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);
        InOrder inOrder = Mockito.inOrder(returns, cooldown);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(inOrder).requestVenueReturn(EXCHANGE_ID);
        then(returns).should(inOrder).applyVenueReturn(EXCHANGE_ID, RETURNED);
        then(returns).should(inOrder).requestVenueReturnPosting(EXCHANGE_ID);
        then(returns).should(inOrder).applyVenueReturnPosting(EXCHANGE_ID, PostingOutcome.POSTED);
        then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
        then(payouts).shouldHaveNoInteractions();
      }

      @Test
      void shouldReturnOnceTheOperatorGivesAnAddress() {
        // given
        given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(null, new ResultWait(RETURN, RETURN_TIMEOUT));
        given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
        orderRecovery();
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(returns).should().requestVenueReturn(EXCHANGE_ID));
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).refundAddressGiven();
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(times(2)).requestVenueReturn(EXCHANGE_ID);
      }

      @Test
      void shouldReturnOnceTheOperatorReleasesAHeldAddress() {
        // given
        given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(null, new ResultWait(RETURN, RETURN_TIMEOUT));
        given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
        orderRecovery();
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(returns).should().requestVenueReturn(EXCHANGE_ID));
        orderRecovery();
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(times(2)).requestVenueReturn(EXCHANGE_ID);
      }

      @Test
      void shouldReturnUnderTheSecondReferenceOnARetryOfAFailedReturn() {
        // given
        var secondAttempt = RETURN + ":2";
        var returnedAgain = new PayoutSignal(secondAttempt, PayoutOutcome.COMPLETED, Asset.BTC,
          new BigDecimal("0.5"), "b6ae22b3aa844210a7041aee7589627c", "0x9c8f", new BigDecimal("0.00002"), null);
        given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(new ResultWait(RETURN, RETURN_TIMEOUT));
        given(returns.applyVenueReturn(EXCHANGE_ID, NOT_RETURNED)).willReturn(PayoutOutcome.FAILED);
        given(returns.applyVenueReturn(EXCHANGE_ID, returnedAgain)).willReturn(PayoutOutcome.COMPLETED);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_FAILED)).willReturn(Recovery.retried(
          new ResultWait(secondAttempt, RETURN_TIMEOUT), 0));
        orderRecovery();
        paidOut(NOT_RETURNED);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(returns).should().applyVenueReturn(EXCHANGE_ID, NOT_RETURNED));
        orderRecovery();
        paidOut(returnedAgain);
        posted(RETURN_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should().applyVenueReturn(EXCHANGE_ID, returnedAgain);
      }

      @Test
      void shouldCoolDownAfterARefusedReturnPosting() {
        // given
        given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(new ResultWait(RETURN, RETURN_TIMEOUT));
        given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
        orderRecovery();
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.REFUSED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should().applyVenueReturnPosting(EXCHANGE_ID, PostingOutcome.REFUSED);
        then(cooldown).should().startCooldown(EXCHANGE_ID);
      }

      private void paidOut(PayoutSignal result) {
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).payoutSettled(result);
      }
    }

    @Nested
    class WhenScreeningAReturn {

      private static final String RETURN = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
      private static final String RETURN_POSTING = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
      private static final ResultWait RETURN_WAIT = new ResultWait(RETURN, Duration.ofHours(2));
      private static final String SECOND_SCREENING = refundScreeningReference(EXCHANGE_ID, 2);
      private static final RefundScreeningStart FIRST = RefundScreeningStart.screening(new ResultWait(
        REFUND_SCREENING, REFUND_SCREENING_TIMEOUT));
      private static final RefundScreeningStart SECOND = RefundScreeningStart.screening(new ResultWait(
        SECOND_SCREENING, REFUND_SCREENING_TIMEOUT));
      private static final PayoutSignal RETURNED = new PayoutSignal(RETURN, PayoutOutcome.COMPLETED, Asset.BTC,
        new BigDecimal("0.5"), "b6ae22b3aa844210a7041aee7589627c", "0x9c8f", new BigDecimal("0.00002"), null);
      private static final PayoutSignal NOT_RETURNED = new PayoutSignal(RETURN, PayoutOutcome.FAILED, Asset.BTC,
        new BigDecimal("0.5"), null, null, null, "refused");

      @BeforeEach
      void orderTheReturn() {
        given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FIRST_FAILED)).willReturn(ConversionStep.STOP);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.returning());
        given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(RETURN_POSTING,
          POSTING_TIMEOUT));
        given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
        willReturn(FIRST).given(refundScreening).requestVenueReturnScreening(EXCHANGE_ID);
        endTheCooldownAtOnce();
        orderSettled(FIRST_FAILED);
      }

      @Test
      void shouldRequestTheReturnOnlyOnceTheScreeningProceeds() {
        // given
        proceedsTo(REFUND_SCREENING, ScreeningDecision.PROCEED, RefundScreeningEnd.refundRequested(RETURN_WAIT));
        orderRecovery();
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
        var waitedForTheDecision = invocationsOf(refundScreening, "applyRefundScreening");
        addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);
        InOrder inOrder = Mockito.inOrder(refundScreening, returns, cooldown);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        assertThat(waitedForTheDecision).isZero();
        then(refundScreening).should(inOrder).requestVenueReturnScreening(EXCHANGE_ID);
        then(refundScreening).should(inOrder).applyRefundScreening(EXCHANGE_ID, REFUND_SCREENING,
          ScreeningDecision.PROCEED);
        then(returns).should(inOrder).applyVenueReturn(EXCHANGE_ID, RETURNED);
        then(returns).should(inOrder).applyVenueReturnPosting(EXCHANGE_ID, PostingOutcome.POSTED);
        then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
        then(returns).should(never()).requestVenueReturn(EXCHANGE_ID);
      }

      @Test
      void shouldWithdrawNothingOnARefusalAndScreenTheOperatorsAddress() {
        // given
        willReturn(FIRST, SECOND).given(refundScreening).requestVenueReturnScreening(EXCHANGE_ID);
        proceedsTo(REFUND_SCREENING, ScreeningDecision.REFUSE, RefundScreeningEnd.stopped());
        proceedsTo(SECOND_SCREENING, ScreeningDecision.PROCEED, RefundScreeningEnd.refundRequested(RETURN_WAIT));
        orderRecovery();
        addressScreened(REFUND_SCREENING, ScreeningDecision.REFUSE);
        await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(
          EXCHANGE_ID, REFUND_SCREENING, ScreeningDecision.REFUSE));
        environment.sleep(Duration.ofHours(1));
        var appliedBeforeTheAddress = invocationsOf(returns, "applyVenueReturn");
        refundAddressGiven();
        addressScreened(SECOND_SCREENING, ScreeningDecision.PROCEED);
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        assertThat(appliedBeforeTheAddress).isZero();
        then(refundScreening).should(times(2)).requestVenueReturnScreening(EXCHANGE_ID);
        then(returns).should().applyVenueReturn(EXCHANGE_ID, RETURNED);
        then(recovery).should(never()).carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_SCREENING_FAILED);
      }

      @Test
      void shouldKeepWaitingWithNothingWithdrawnAfterARefusal() {
        // given
        proceedsTo(REFUND_SCREENING, ScreeningDecision.REFUSE, RefundScreeningEnd.stopped());
        orderRecovery();

        // when
        addressScreened(REFUND_SCREENING, ScreeningDecision.REFUSE);

        // then
        await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(
          EXCHANGE_ID, REFUND_SCREENING, ScreeningDecision.REFUSE));
        environment.sleep(Duration.ofDays(7));
        then(returns).should(never()).applyVenueReturn(eq(EXCHANGE_ID), any());
        then(returns).should(never()).requestVenueReturnPosting(EXCHANGE_ID);
        assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      }

      @Test
      void shouldStopForAnOperatorPastTheTimeoutAndStillApplyALateProceed() {
        // given
        proceedsTo(REFUND_SCREENING, ScreeningDecision.PROCEED, RefundScreeningEnd.refundRequested(RETURN_WAIT));
        orderRecovery();
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
        environment.sleep(REFUND_SCREENING_TIMEOUT.plusMinutes(1));
        await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().refundScreeningTimedOut(
          EXCHANGE_ID, REFUND_SCREENING));
        environment.sleep(REFUND_SCREENING_TIMEOUT.multipliedBy(2));
        addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(refundScreening).should(times(1)).refundScreeningTimedOut(EXCHANGE_ID, REFUND_SCREENING);
        then(returns).should().applyVenueReturn(EXCHANGE_ID, RETURNED);
      }

      @Test
      void shouldWithdrawNothingOnALateProceedForAnEarlierAddress() {
        // given
        willReturn(FIRST, SECOND).given(refundScreening).requestVenueReturnScreening(EXCHANGE_ID);
        orderRecovery();
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
        environment.sleep(REFUND_SCREENING_TIMEOUT.plusMinutes(1));
        await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().refundScreeningTimedOut(
          EXCHANGE_ID, REFUND_SCREENING));
        refundAddressGiven();
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(refundScreening).should(times(2)).requestVenueReturnScreening(EXCHANGE_ID));

        // when
        addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);

        // then
        environment.sleep(Duration.ofMinutes(1));
        then(refundScreening).should(never()).applyRefundScreening(EXCHANGE_ID, REFUND_SCREENING,
          ScreeningDecision.PROCEED);
        then(returns).should(never()).applyVenueReturn(eq(EXCHANGE_ID), any());
        assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      }

      @Test
      void shouldScreenOnceTheOperatorGivesAnAddressForAReturnWithNone() {
        // given
        willReturn(RefundScreeningStart.none(), FIRST).given(refundScreening).requestVenueReturnScreening(
          EXCHANGE_ID);
        proceedsTo(REFUND_SCREENING, ScreeningDecision.PROCEED, RefundScreeningEnd.refundRequested(RETURN_WAIT));
        orderRecovery();
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
        refundAddressGiven();
        addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(refundScreening).should(times(2)).requestVenueReturnScreening(EXCHANGE_ID);
        then(returns).should().applyVenueReturn(EXCHANGE_ID, RETURNED);
      }

      @Test
      void shouldScreenAgainBeforeRetryingAFailedReturn() {
        // given
        var secondAttempt = RETURN + ":2";
        var returnedAgain = new PayoutSignal(secondAttempt, PayoutOutcome.COMPLETED, Asset.BTC,
          new BigDecimal("0.5"), "b6ae22b3aa844210a7041aee7589627c", "0x9c8f", new BigDecimal("0.00002"), null);
        willReturn(FIRST, SECOND).given(refundScreening).requestVenueReturnScreening(EXCHANGE_ID);
        proceedsTo(REFUND_SCREENING, ScreeningDecision.PROCEED, RefundScreeningEnd.refundRequested(RETURN_WAIT));
        proceedsTo(SECOND_SCREENING, ScreeningDecision.PROCEED, RefundScreeningEnd.refundRequested(new ResultWait(
          secondAttempt, Duration.ofHours(2))));
        given(returns.applyVenueReturn(EXCHANGE_ID, NOT_RETURNED)).willReturn(PayoutOutcome.FAILED);
        given(returns.applyVenueReturn(EXCHANGE_ID, returnedAgain)).willReturn(PayoutOutcome.COMPLETED);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_FAILED)).willReturn(Recovery.restarted());
        orderRecovery();
        addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
        paidOut(NOT_RETURNED);
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(returns).should().applyVenueReturn(EXCHANGE_ID, NOT_RETURNED));
        orderRecovery();
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(refundScreening).should(times(2)).requestVenueReturnScreening(EXCHANGE_ID));
        addressScreened(SECOND_SCREENING, ScreeningDecision.PROCEED);
        paidOut(returnedAgain);
        posted(RETURN_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(refundScreening).should().applyRefundScreening(EXCHANGE_ID, SECOND_SCREENING,
          ScreeningDecision.PROCEED);
        then(returns).should().applyVenueReturn(EXCHANGE_ID, returnedAgain);
      }

      private void proceedsTo(String reference, ScreeningDecision decision, RefundScreeningEnd end) {
        willReturn(end).given(refundScreening).applyRefundScreening(EXCHANGE_ID, reference, decision);
      }

      private void refundAddressGiven() {
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).refundAddressGiven();
      }

      private void addressScreened(String reference, ScreeningDecision decision) {
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
          .addressScreened(new AddressScreeningSignal(reference, decision));
      }

      private void paidOut(PayoutSignal result) {
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).payoutSettled(result);
      }
    }

    private void orderSettled(VenueOrderSignal result) {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).venueOrderSettled(result);
    }
  }

  @Nested
  class WhenPayingOut {

    private static final String ORDER = venueOrderReference(EXCHANGE_ID, 1);
    private static final String ORDER_POSTING = venueOrderPostingReference(EXCHANGE_ID, 1);
    private static final String PAYOUT = payoutReference(EXCHANGE_ID);
    private static final String PAYOUT_POSTING = payoutPostingReference(EXCHANGE_ID);
    private static final Duration PAYOUT_TIMEOUT = Duration.ofHours(2);
    private static final VenueOrderSignal FILLED = new VenueOrderSignal(ORDER, VenueOrderOutcome.COMPLETED,
      "12569099453", Asset.BTC, new BigDecimal("0.5"), new BigDecimal("0"), new BigDecimal("0"), Asset.ETH,
      new BigDecimal("8.1234"), new BigDecimal("0.0081234"), null);
    private static final PayoutSignal PAID_OUT = new PayoutSignal(PAYOUT, PayoutOutcome.COMPLETED, Asset.ETH,
      new BigDecimal("8.07470021"), "b6ae22b3aa844210a7041aee7589627c", "0x9fc7", new BigDecimal("0.0004"), null);
    private static final PayoutSignal NOT_PAID_OUT = new PayoutSignal(PAYOUT, PayoutOutcome.FAILED, Asset.ETH,
      new BigDecimal("8.07470021"), null, null, null, "refused");

    @BeforeEach
    void convert() {
      given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(ORDER, Duration.ofMinutes(30)));
      given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, FILLED)).willReturn(ConversionStep.POST_THEN_END);
      given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 1)).willReturn(new ResultWait(ORDER_POSTING,
        POSTING_TIMEOUT));
      given(payouts.requestPayout(EXCHANGE_ID)).willReturn(new ResultWait(PAYOUT, PAYOUT_TIMEOUT));
      given(payoutPosting.requestPayoutPosting(EXCHANGE_ID)).willReturn(new ResultWait(PAYOUT_POSTING,
        POSTING_TIMEOUT));
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      settled(COMPLETED);
      credited(CREDIT_REFERENCE);
      posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).venueOrderSettled(FILLED);
      posted(ORDER_POSTING, PostingOutcome.POSTED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));
    }

    @Test
    void shouldPayOutThenPostThePayoutAndComplete() {
      // given
      endTheCooldownAtOnce();
      given(payouts.applyPayout(EXCHANGE_ID, PAID_OUT)).willReturn(PayoutOutcome.COMPLETED);
      paidOut(PAID_OUT);
      posted(PAYOUT_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(venueOrderPosting, payouts, payoutPosting);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(venueOrderPosting).should(inOrder).applyVenueOrderPosting(EXCHANGE_ID, 1, ORDER_POSTING,
        PostingOutcome.POSTED);
      then(payouts).should(inOrder).requestPayout(EXCHANGE_ID);
      then(payouts).should(inOrder).applyPayout(EXCHANGE_ID, PAID_OUT);
      then(payoutPosting).should(inOrder).requestPayoutPosting(EXCHANGE_ID);
      then(payoutPosting).should(inOrder).applyPayoutPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    }

    @Test
    void shouldStopForAnOperatorOnAFailedPayout() {
      // given
      given(payouts.applyPayout(EXCHANGE_ID, NOT_PAID_OUT)).willReturn(PayoutOutcome.FAILED);
      paidOut(NOT_PAID_OUT);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payouts).should().applyPayout(EXCHANGE_ID, NOT_PAID_OUT));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(payoutPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldCompleteWhenThePayoutPostingIsRefused() {
      // given
      endTheCooldownAtOnce();
      given(payouts.applyPayout(EXCHANGE_ID, PAID_OUT)).willReturn(PayoutOutcome.COMPLETED);
      paidOut(PAID_OUT);
      posted(PAYOUT_POSTING, PostingOutcome.REFUSED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(payoutPosting).should().applyPayoutPosting(EXCHANGE_ID, PostingOutcome.REFUSED);
    }

    @Test
    void shouldStopForAnOperatorAndApplyAPayoutThatArrivesAfterTheTimeout() {
      // given
      given(payouts.applyPayout(EXCHANGE_ID, PAID_OUT)).willReturn(PayoutOutcome.COMPLETED);
      environment.sleep(PAYOUT_TIMEOUT.plusMinutes(1));
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payouts).should().payoutTimedOut(EXCHANGE_ID));

      // when
      paidOut(PAID_OUT);

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payoutPosting).should().requestPayoutPosting(EXCHANGE_ID));
    }

    @Test
    void shouldApplyAFailedPayoutThatArrivesAfterTheTimeoutAndKeepWaiting() {
      // given
      given(payouts.applyPayout(EXCHANGE_ID, NOT_PAID_OUT)).willReturn(PayoutOutcome.FAILED);
      environment.sleep(PAYOUT_TIMEOUT.plusMinutes(1));
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payouts).should().payoutTimedOut(EXCHANGE_ID));

      // when
      paidOut(NOT_PAID_OUT);

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payouts).should().applyPayout(EXCHANGE_ID, NOT_PAID_OUT));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(payoutPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldApplyARedeliveredPayoutResultOnce() {
      // given
      endTheCooldownAtOnce();
      given(payouts.applyPayout(EXCHANGE_ID, PAID_OUT)).willReturn(PayoutOutcome.COMPLETED);
      paidOut(PAID_OUT);
      paidOut(PAID_OUT);
      posted(PAYOUT_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(payouts).should(times(1)).applyPayout(EXCHANGE_ID, PAID_OUT);
    }

    @Test
    void shouldStopForAnOperatorAndKeepWaitingWhenNoPayoutPostingResultComesInTime() {
      // given
      given(payouts.applyPayout(EXCHANGE_ID, PAID_OUT)).willReturn(PayoutOutcome.COMPLETED);
      paidOut(PAID_OUT);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payoutPosting).should().requestPayoutPosting(EXCHANGE_ID));

      // when
      environment.sleep(POSTING_TIMEOUT.plusMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payoutPosting).should().payoutPostingTimedOut(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldIgnoreAPayoutResultForAnotherReference() {
      // given
      var other = new PayoutSignal("another", PayoutOutcome.COMPLETED, Asset.ETH, new BigDecimal("1"), null, "0x1",
        new BigDecimal("0"), null);
      paidOut(other);

      // when
      environment.sleep(Duration.ofMinutes(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(payouts).should(never()).applyPayout(EXCHANGE_ID, other);
    }

    @Test
    void shouldPayOutUnderTheSecondReferenceOnARetryOfAFailedPayout() {
      // given
      endTheCooldownAtOnce();
      var secondAttempt = PAYOUT + ":2";
      var paidOutAgain = new PayoutSignal(secondAttempt, PayoutOutcome.COMPLETED, Asset.ETH,
        new BigDecimal("8.07470021"), "b6ae22b3aa844210a7041aee7589627c", "0x9fc7", new BigDecimal("0.0004"), null);
      given(payouts.applyPayout(EXCHANGE_ID, NOT_PAID_OUT)).willReturn(PayoutOutcome.FAILED);
      given(payouts.applyPayout(EXCHANGE_ID, paidOutAgain)).willReturn(PayoutOutcome.COMPLETED);
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(Recovery.retried(
        new ResultWait(secondAttempt, PAYOUT_TIMEOUT), 0));
      paidOut(NOT_PAID_OUT);
      orderRecovery();
      paidOut(paidOutAgain);
      posted(PAYOUT_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(payouts).should().applyPayout(EXCHANGE_ID, paidOutAgain);
      then(payoutPosting).should().applyPayoutPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    }

    @Test
    void shouldRequestTheSamePayoutAgainOnARetryAfterATimeout() {
      // given
      endTheCooldownAtOnce();
      given(payouts.applyPayout(EXCHANGE_ID, PAID_OUT)).willReturn(PayoutOutcome.COMPLETED);
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(Recovery.retried(
        new ResultWait(PAYOUT, PAYOUT_TIMEOUT), 0));
      environment.sleep(PAYOUT_TIMEOUT.plusMinutes(1));
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(payouts).should().payoutTimedOut(EXCHANGE_ID));
      orderRecovery();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED));
      paidOut(PAID_OUT);
      posted(PAYOUT_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(payouts).should().applyPayout(EXCHANGE_ID, PAID_OUT);
    }

    @Nested
    class WhenReturningAConvertedDeposit {

      private static final String SELL_BACK = venueOrderReference(EXCHANGE_ID, 2);
      private static final String SELL_BACK_POSTING = venueOrderPostingReference(EXCHANGE_ID, 2);
      private static final String THIRD_SELL_BACK = venueOrderReference(EXCHANGE_ID, 3);
      private static final String THIRD_SELL_BACK_POSTING = venueOrderPostingReference(EXCHANGE_ID, 3);
      private static final Duration ORDER_TIMEOUT = Duration.ofMinutes(30);
      private static final String SHORTFALL = EXCHANGE_ID + ":VENUE_RETURN_SHORTFALL";
      private static final String SURPLUS = EXCHANGE_ID + ":VENUE_RETURN_SURPLUS_POSTING_TRIGGERED";
      private static final String RETURN = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
      private static final String RETURN_POSTING = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
      private static final Duration RETURN_TIMEOUT = Duration.ofHours(2);
      private static final VenueOrderSignal SOLD_BACK = new VenueOrderSignal(SELL_BACK, VenueOrderOutcome.COMPLETED,
        "12569099455", Asset.ETH, new BigDecimal("8.1152766"), new BigDecimal("0"), new BigDecimal("0"), Asset.BTC,
        new BigDecimal("0.49"), new BigDecimal("0.0005"), null);
      private static final VenueOrderSignal PART_SOLD_BACK = new VenueOrderSignal(SELL_BACK,
        VenueOrderOutcome.COMPLETED, "12569099455", Asset.ETH, new BigDecimal("5"), new BigDecimal("3.1152766"),
        new BigDecimal("3.1152766"), Asset.BTC, new BigDecimal("0.3"), new BigDecimal("0.0003"), null);
      private static final VenueOrderSignal NOT_SOLD_BACK = new VenueOrderSignal(SELL_BACK, VenueOrderOutcome.FAILED,
        null, null, null, null, null, null, null, null, "refused");
      private static final VenueOrderSignal THIRD_SOLD_BACK = new VenueOrderSignal(THIRD_SELL_BACK,
        VenueOrderOutcome.COMPLETED, "12569099456", Asset.ETH, new BigDecimal("3.1152766"), new BigDecimal("0"),
        new BigDecimal("0"), Asset.BTC, new BigDecimal("0.19"), new BigDecimal("0.0002"), null);
      private static final PayoutSignal RETURNED = new PayoutSignal(RETURN, PayoutOutcome.COMPLETED, Asset.BTC,
        new BigDecimal("0.5"), "b6ae22b3aa844210a7041aee7589627c", "0x9c8f", new BigDecimal("0.00002"), null);

      @BeforeEach
      void stopThePayout() {
        given(payouts.applyPayout(EXCHANGE_ID, NOT_PAID_OUT)).willReturn(PayoutOutcome.FAILED);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(Recovery.returning());
        given(returns.requestSellBack(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK, ORDER_TIMEOUT));
        given(returns.applySellBack(EXCHANGE_ID, SOLD_BACK)).willReturn(ConversionStep.POST_THEN_END);
        given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_POSTING,
          POSTING_TIMEOUT));
        given(returns.applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.POSTED))
          .willReturn(SellBackPostingEnd.SOLD_BACK);
        given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.none());
        given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(new ResultWait(RETURN, RETURN_TIMEOUT));
        given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
        given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(RETURN_POSTING,
          POSTING_TIMEOUT));
        endTheCooldownAtOnce();
        paidOut(NOT_PAID_OUT);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(payouts).should().applyPayout(EXCHANGE_ID, NOT_PAID_OUT));
      }

      @Test
      void shouldSellBackWriteOffTheShortfallThenScreenAndReturnTheSweptAmount() {
        // given
        given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.shortfall(SHORTFALL));
        orderRecovery();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        shortfallSettled(SHORTFALL, true);
        returned();
        InOrder inOrder = Mockito.inOrder(returns, refundScreening, cooldown);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(inOrder).requestSellBack(EXCHANGE_ID);
        then(returns).should(inOrder).applySellBack(EXCHANGE_ID, SOLD_BACK);
        then(returns).should(inOrder).requestSellBackPosting(EXCHANGE_ID);
        then(returns).should(inOrder).applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.POSTED);
        then(returns).should(inOrder).settleSellBack(EXCHANGE_ID);
        then(returns).should(inOrder).applyShortfall(EXCHANGE_ID, SHORTFALL, true);
        then(refundScreening).should(inOrder).requestVenueReturnScreening(EXCHANGE_ID);
        then(returns).should(inOrder).applyVenueReturn(EXCHANGE_ID, RETURNED);
        then(returns).should(inOrder).applyVenueReturnPosting(EXCHANGE_ID, PostingOutcome.POSTED);
        then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
        then(payoutPosting).shouldHaveNoInteractions();
      }

      @Test
      void shouldWaitForTheShortfallAgainUnderItsNextOriginWhenTheWriteOffIsRejected() {
        // given
        var secondShortfall = SHORTFALL + ":2";
        given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.shortfall(SHORTFALL));
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED)).willReturn(
          Recovery.retried(new ResultWait(secondShortfall, Duration.ZERO), 0));
        orderRecovery();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        shortfallSettled(SHORTFALL, false);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(returns).should().applyShortfall(EXCHANGE_ID, SHORTFALL, false));
        orderRecovery();
        shortfallSettled(secondShortfall, true);
        returned();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should().applyShortfall(EXCHANGE_ID, secondShortfall, true);
        then(returns).should().applyVenueReturn(EXCHANGE_ID, RETURNED);
      }

      @Test
      void shouldKeepWaitingWithNoTimeoutForItsOwnShortfall() {
        // given
        given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.shortfall(SHORTFALL));
        orderRecovery();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(returns).should().settleSellBack(EXCHANGE_ID));
        shortfallSettled("another-origin", true);

        // when
        environment.sleep(Duration.ofDays(30));

        // then
        assertThat(new Waiting(status(), invocationsOf(returns, "applyShortfall"),
          invocationsOf(refundScreening, "requestVenueReturnScreening"))).isEqualTo(new Waiting(
            WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 0, 0));
      }

      @Test
      void shouldSellTheRemainderBackOnARetryAfterAPartFill() {
        // given
        given(returns.applySellBack(EXCHANGE_ID, PART_SOLD_BACK)).willReturn(ConversionStep.POST_THEN_REPRICE);
        given(returns.applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.POSTED))
          .willReturn(SellBackPostingEnd.REMAINDER_LEFT);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_FAILED)).willReturn(Recovery.retried(
          new ResultWait(THIRD_SELL_BACK, ORDER_TIMEOUT), 0));
        given(returns.applySellBack(EXCHANGE_ID, THIRD_SOLD_BACK)).willReturn(ConversionStep.POST_THEN_END);
        given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_POSTING,
          POSTING_TIMEOUT), new ResultWait(THIRD_SELL_BACK_POSTING, POSTING_TIMEOUT));
        given(returns.applySellBackPosting(EXCHANGE_ID, THIRD_SELL_BACK_POSTING, PostingOutcome.POSTED))
          .willReturn(SellBackPostingEnd.SOLD_BACK);
        orderRecovery();
        sellBackSettled(PART_SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(returns).should().applySellBackPosting(
          EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.POSTED));
        orderRecovery();
        sellBackSettled(THIRD_SOLD_BACK);
        posted(THIRD_SELL_BACK_POSTING, PostingOutcome.POSTED);
        returned();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should().applySellBack(EXCHANGE_ID, THIRD_SOLD_BACK);
        then(returns).should().applySellBackPosting(EXCHANGE_ID, THIRD_SELL_BACK_POSTING, PostingOutcome.POSTED);
        then(returns).should(times(1)).settleSellBack(EXCHANGE_ID);
      }

      @Test
      void shouldSellBackUnderTheNextReferenceOnARetryOfARejectedSellBack() {
        // given
        given(returns.applySellBack(EXCHANGE_ID, NOT_SOLD_BACK)).willReturn(ConversionStep.STOP);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_FAILED)).willReturn(Recovery.retried(
          new ResultWait(THIRD_SELL_BACK, ORDER_TIMEOUT), 0));
        given(returns.applySellBack(EXCHANGE_ID, THIRD_SOLD_BACK)).willReturn(ConversionStep.POST_THEN_END);
        given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(THIRD_SELL_BACK_POSTING,
          POSTING_TIMEOUT));
        given(returns.applySellBackPosting(EXCHANGE_ID, THIRD_SELL_BACK_POSTING, PostingOutcome.POSTED))
          .willReturn(SellBackPostingEnd.SOLD_BACK);
        orderRecovery();
        sellBackSettled(NOT_SOLD_BACK);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(returns).should().applySellBack(EXCHANGE_ID, NOT_SOLD_BACK));
        orderRecovery();
        sellBackSettled(THIRD_SOLD_BACK);
        posted(THIRD_SELL_BACK_POSTING, PostingOutcome.POSTED);
        returned();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should().applySellBack(EXCHANGE_ID, THIRD_SOLD_BACK);
        then(returns).should(times(1)).requestSellBackPosting(EXCHANGE_ID);
      }

      @Test
      void shouldPostARefusedSellBackPostingUnderTheSecondReferenceOnARetry() {
        // given
        var secondAttempt = SELL_BACK_POSTING + ":2";
        given(returns.applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.REFUSED))
          .willReturn(SellBackPostingEnd.REFUSED);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_POSTING_FAILED)).willReturn(
          Recovery.retried(new ResultWait(secondAttempt, POSTING_TIMEOUT), 0));
        given(returns.applySellBackPosting(EXCHANGE_ID, secondAttempt, PostingOutcome.POSTED))
          .willReturn(SellBackPostingEnd.SOLD_BACK);
        orderRecovery();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.REFUSED);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(returns).should().applySellBackPosting(
          EXCHANGE_ID, SELL_BACK_POSTING, PostingOutcome.REFUSED));
        orderRecovery();
        posted(secondAttempt, PostingOutcome.POSTED);
        returned();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should().applySellBackPosting(EXCHANGE_ID, secondAttempt, PostingOutcome.POSTED);
        then(returns).should().settleSellBack(EXCHANGE_ID);
      }

      @Test
      void shouldPostASurplusBeforeTheReturn() {
        // given
        given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.surplus(new ResultWait(SURPLUS,
          POSTING_TIMEOUT)));
        orderRecovery();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        posted(SURPLUS, PostingOutcome.POSTED);
        returned();
        InOrder inOrder = Mockito.inOrder(returns, refundScreening);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(inOrder).applySurplusPosting(EXCHANGE_ID, SURPLUS, PostingOutcome.POSTED);
        then(refundScreening).should(inOrder).requestVenueReturnScreening(EXCHANGE_ID);
      }

      @Test
      void shouldGoStraightOnToTheReturnWhenNothingIsLeftToSettle() {
        // given
        orderRecovery();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        returned();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        assertThat(List.of(invocationsOf(returns, "applyShortfall"), invocationsOf(returns, "applySurplusPosting"),
          invocationsOf(returns, "applyVenueReturnPosting"))).containsExactly(0L, 0L, 1L);
      }

      @Test
      void shouldSellBackOnceTheOperatorGivesAnAddress() {
        // given
        given(returns.requestSellBack(EXCHANGE_ID)).willReturn(null, new ResultWait(SELL_BACK, ORDER_TIMEOUT));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(returns).should().requestSellBack(EXCHANGE_ID));
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).refundAddressGiven();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        returned();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(times(2)).requestSellBack(EXCHANGE_ID);
        then(returns).should().applySellBack(EXCHANGE_ID, SOLD_BACK);
      }

      @Test
      void shouldSellBackOnceTheOperatorReleasesAHeldAddress() {
        // given
        given(returns.requestSellBack(EXCHANGE_ID)).willReturn(null, new ResultWait(SELL_BACK, ORDER_TIMEOUT));
        orderRecovery();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(returns).should().requestSellBack(EXCHANGE_ID));
        orderRecovery();
        sellBackSettled(SOLD_BACK);
        posted(SELL_BACK_POSTING, PostingOutcome.POSTED);
        returned();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(returns).should(times(2)).requestSellBack(EXCHANGE_ID);
      }

      private record Waiting(WorkflowExecutionStatus status, long shortfallsApplied, long returnsScreened) {
      }

      private void returned() {
        paidOut(RETURNED);
        posted(RETURN_POSTING, PostingOutcome.POSTED);
      }

      private void sellBackSettled(VenueOrderSignal result) {
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).venueOrderSettled(result);
      }

      private void shortfallSettled(String origin, boolean posted) {
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).shortfallSettled(
          new ShortfallSignal(origin, posted));
      }
    }

    @Nested
    class WhenCoolingDown {

      private static final DepositSignal OTHER_DEPOSIT = depositSignal(OTHER_TRANSFER_ID, 0);

      @BeforeEach
      void payOut() {
        given(payouts.applyPayout(EXCHANGE_ID, PAID_OUT)).willReturn(PayoutOutcome.COMPLETED);
        given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now().plus(COOLDOWN));
        paidOut(PAID_OUT);
      }

      @Test
      void shouldStartTheCooldownThenReleaseTheAddressWhenItEndsAndComplete() {
        // given
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);
        InOrder inOrder = Mockito.inOrder(payoutPosting, cooldown);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(payoutPosting).should(inOrder).applyPayoutPosting(EXCHANGE_ID, PostingOutcome.POSTED);
        then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
        then(cooldown).should(inOrder).releaseAddress(EXCHANGE_ID);
        then(cooldown).should(never()).holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
      }

      @Test
      void shouldStartTheCooldownAfterARefusedPayoutPosting() {
        // given
        posted(PAYOUT_POSTING, PostingOutcome.REFUSED);
        InOrder inOrder = Mockito.inOrder(payoutPosting, cooldown);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(payoutPosting).should(inOrder).applyPayoutPosting(EXCHANGE_ID, PostingOutcome.REFUSED);
        then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
        then(cooldown).should(inOrder).releaseAddress(EXCHANGE_ID);
      }

      @Test
      void shouldNotReleaseTheAddressAnHourBeforeTheCooldownEnds() {
        // given
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));

        // when
        environment.sleep(COOLDOWN.minusHours(1));

        // then
        assertThat(new Cooling(status(), invocationsOf(cooldown, "releaseAddress")))
          .isEqualTo(new Cooling(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING, 0));
      }

      @Test
      void shouldKeepTheAddressForAnotherTransferReportedDuringTheCooldownAndComplete() {
        // given
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);
        await().atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
        environment.sleep(Duration.ofDays(1));
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(OTHER_DEPOSIT);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(cooldown).should().holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
        then(cooldown).should(never()).releaseAddress(EXCHANGE_ID);
        then(activities).should(never()).recordDeposit(EXCHANGE_ID, OTHER_DEPOSIT);
      }

      @Test
      void shouldKeepTheAddressAsSoonAsTheCooldownStartsForAnotherTransferReportedDuringThePayout() {
        // given
        var heldAt = new AtomicReference<Instant>();
        willAnswer(invocation -> {
          heldAt.set(now());
          return null;
        }).given(cooldown).holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(OTHER_DEPOSIT);
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);
        var started = now();

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(cooldown).should().holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
        then(cooldown).should(never()).releaseAddress(EXCHANGE_ID);
        assertThat(Duration.between(started, heldAt.get())).isLessThan(COOLDOWN);
      }

      @Test
      void shouldLeaveTheAddressToTheRecordOfALaterDepositAndRelease() {
        // given
        given(activities.recordLaterDeposit(EXCHANGE_ID, OTHER_DEPOSIT)).willReturn(new LaterDeposit(false));
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(OTHER_DEPOSIT);
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(activities).should().recordLaterDeposit(EXCHANGE_ID, OTHER_DEPOSIT);
        then(cooldown).should().releaseAddress(EXCHANGE_ID);
        then(cooldown).should(never()).holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
      }

      @Test
      void shouldKeepTheAddressForALaterDepositRecordedOnceThePayoutIsPosted() {
        // given
        given(activities.recordLaterDeposit(EXCHANGE_ID, OTHER_DEPOSIT)).willAnswer(invocation -> {
          Thread.sleep(2_000);
          return new LaterDeposit(true);
        });
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(OTHER_DEPOSIT);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(cooldown).should().holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
        then(cooldown).should(never()).releaseAddress(EXCHANGE_ID);
      }

      @Test
      void shouldIgnoreAnotherReportOfTheExchangesOwnDeposit() {
        // given
        var ownDeposit = depositSignal(3);
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(ownDeposit);
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(cooldown).should().releaseAddress(EXCHANGE_ID);
        then(cooldown).should(never()).holdAddress(EXCHANGE_ID, SOME_TRANSFER_ID);
      }

      @Test
      void shouldReleaseTheAddressWhenTheOtherTransferIsDroppedBeforeTheCooldownStarts() {
        // given
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(OTHER_DEPOSIT);
        dropped(OTHER_TRANSFER_ID);
        client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(OTHER_DEPOSIT);
        posted(PAYOUT_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(cooldown).should().releaseAddress(EXCHANGE_ID);
        then(cooldown).should(never()).holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
      }
    }

    private void paidOut(PayoutSignal result) {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).payoutSettled(result);
    }
  }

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
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(REFUSED)));

      // then
      assertThat(sweepRequests()).isEqualTo(1);
      then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(REFUSED));
      then(venueCredit).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAfterOneAttemptWhenTheAddressIsForAnotherAsset() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(OTHER_ASSET);
      screenTheDepositClear();

      // when
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(OTHER_ASSET)));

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
      environment.sleep(Duration.ofMinutes(15));
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE)));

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
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, FAILED));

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
      environment.sleep(Duration.ofMinutes(15));
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, FAILED));

      // then
      then(sweep).should().applySweep(EXCHANGE_ID, FAILED);
    }

    @Test
    void shouldCheckAndRequestTheSweepAgainOnARestart() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(REFUSED).willReturn(new ResultWait(SWEEP_REFERENCE,
        SWEEP_TIMEOUT));
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.restarted());
      screenTheDepositClear();
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID,
        causeOf(REFUSED)));
      orderRecovery();
      settled(COMPLETED);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, COMPLETED));

      // then
      then(sweep).should(times(2)).checkAmountReceived(EXCHANGE_ID);
      assertThat(sweepRequests()).isEqualTo(2);
    }

    @Test
    void shouldCheckTheAmountAgainOnARestartAfterTheCheckFailed() {
      // given
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willThrow(REFUSED)
        .willReturn(AmountCheckResult.of(AmountCheck.WITHIN_LIMITS));
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.restarted());
      screenTheDepositClear();
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID,
        causeOf(REFUSED)));
      orderRecovery();
      settled(COMPLETED);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, COMPLETED));

      // then
      assertThat(sweepRequests()).isEqualTo(1);
    }

    @Test
    void shouldWaitForAnOperatorAgainWhenTheRestartedSweepCannotBeRequested() {
      // given
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(REFUSED);
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.restarted());
      screenTheDepositClear();
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID,
        causeOf(REFUSED)));

      // when
      orderRecovery();

      // then
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should(times(2)).sweepUnrequested(EXCHANGE_ID,
        causeOf(REFUSED)));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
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

    private static String causeOf(RuntimeException exception) {
      return "message='" + exception.getMessage() + "', type='" + exception.getClass().getName()
        + "', nonRetryable=false";
    }
  }

  @Nested
  class WhenTheAmountIsOutsideTheLimits {

    private static final String REFUND = refundReference(EXCHANGE_ID);
    private static final String REFUND_POSTING = refundPostingReference(EXCHANGE_ID);
    private static final Duration REFUND_TIMEOUT = Duration.ofHours(2);
    private static final RefundReason REASON = RefundReason.AMOUNT_OUTSIDE_LIMITS;
    private static final TransferSignal REFUNDED = new TransferSignal(REFUND, TransferOutcome.COMPLETED,
      SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    private static final TransferSignal NOT_REFUNDED = new TransferSignal(REFUND, TransferOutcome.FAILED, null, null,
      null);
    private static final RuntimeException REFUSED = DependencyRefusedException.unusableAnswer("custody-service",
      "a network fee that is missing", null);
    private static final RuntimeException UNAVAILABLE = DependencyUnavailableException.of("custody-service", 503,
      new IllegalStateException("503 from custody-service"));

    @BeforeEach
    void checkTheAmountOutside() {
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
      given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(REFUND_POSTING,
        POSTING_TIMEOUT));
    }

    @Test
    void shouldRefundInsteadOfSweepingThenPostTheRefundAndComplete() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(sweep, refunds, refundPosting, cooldown);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(sweep).should(inOrder).checkAmountReceived(EXCHANGE_ID);
      then(refunds).should(inOrder).requestRefund(EXCHANGE_ID, REASON);
      then(refunds).should(inOrder).applyRefund(EXCHANGE_ID, REFUNDED);
      then(refundPosting).should(inOrder).requestRefundPosting(EXCHANGE_ID);
      then(refundPosting).should(inOrder).applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE,
        PostingOutcome.POSTED);
      then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
      then(cooldown).should(inOrder).releaseAddress(EXCHANGE_ID);
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
      then(refunds).should(never()).refundTimedOut(EXCHANGE_ID);
    }

    @Test
    void shouldApplyAFailedRefundAndRequestNoPosting() {
      // given
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      settled(NOT_REFUNDED);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, NOT_REFUNDED));

      // then
      then(refunds).should().applyRefund(EXCHANGE_ID, NOT_REFUNDED);
      then(refundPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldCompleteWithoutWaitingWhenNoRefundTransferWasRequested() {
      // given
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should().requestRefund(EXCHANGE_ID, REASON);
      then(refunds).should(never()).refundUnrequested(EXCHANGE_ID, REASON, causeOf(REFUSED));
      then(refundPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAndApplyARefundThatArrivesAfterTheTimeout() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().requestRefund(EXCHANGE_ID, REASON));
      environment.sleep(REFUND_TIMEOUT.plusMinutes(1));
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(refunds, refundPosting);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should(inOrder).refundTimedOut(EXCHANGE_ID);
      then(refunds).should(inOrder).applyRefund(EXCHANGE_ID, REFUNDED);
      then(refundPosting).should(inOrder).applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE,
        PostingOutcome.POSTED);
    }

    @Test
    void shouldStopForAnOperatorAndApplyAFailedRefundThatArrivesAfterTheTimeout() {
      // given
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().requestRefund(EXCHANGE_ID, REASON));
      environment.sleep(REFUND_TIMEOUT.plusMinutes(1));
      settled(NOT_REFUNDED);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, NOT_REFUNDED));

      // then
      then(refunds).should().refundTimedOut(EXCHANGE_ID);
      then(refunds).should().applyRefund(EXCHANGE_ID, NOT_REFUNDED);
      then(refundPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAndKeepWaitingWhenNoRefundPostingResultComesInTime() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      settled(REFUNDED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refundPosting).should().requestRefundPosting(EXCHANGE_ID));
      environment.sleep(POSTING_TIMEOUT.plusMinutes(1));
      posted(REFUND_POSTING, PostingOutcome.REFUSED);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(refundPosting).should().applyRefundPosting(EXCHANGE_ID,
        REFUND_POSTING_REFERENCE, PostingOutcome.REFUSED));

      // then
      then(refundPosting).should().refundPostingTimedOut(EXCHANGE_ID);
      then(refundPosting).should().applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE, PostingOutcome.REFUSED);
    }

    @Test
    void shouldStartTheCooldownAfterARefusedRefundPosting() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.REFUSED);
      InOrder inOrder = Mockito.inOrder(refundPosting, cooldown);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().releaseAddress(EXCHANGE_ID));

      // then
      then(refundPosting).should(inOrder).applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE,
        PostingOutcome.REFUSED);
      then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
      then(cooldown).should(inOrder).releaseAddress(EXCHANGE_ID);
    }

    @Test
    void shouldLeaveTheAddressOfATransferReportedWhileTheDepositWasConfirmingToItsRecord() {
      // given
      var other = depositSignal(OTHER_TRANSFER_ID, 0);
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(0))).willReturn(DepositProgress.CONFIRMING);
      given(activities.recordDeposit(EXCHANGE_ID, other)).willReturn(DepositProgress.CONFIRMING);
      given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
      start(now().plus(Duration.ofHours(24)));
      signal(seenDeposit(0));
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).depositSeen(other);
      signal(seenDeposit(2));
      posted(POSTING_REFERENCE, PostingOutcome.POSTED);
      screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(cooldown).should().releaseAddress(EXCHANGE_ID);
      then(cooldown).should(never()).holdAddress(EXCHANGE_ID, OTHER_TRANSFER_ID);
      then(activities).should(never()).recordLaterDeposit(EXCHANGE_ID, other);
    }

    @Test
    void shouldApplyARedeliveredRefundResultOnceAndIgnoreOneForAnotherReference() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      settled(new TransferSignal(sweepReference(EXCHANGE_ID), TransferOutcome.FAILED, null, null, null));
      settled(REFUNDED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should(times(1)).applyRefund(EXCHANGE_ID, REFUNDED);
      then(refundPosting).should(times(1)).requestRefundPosting(EXCHANGE_ID);
    }

    @Test
    void shouldStopForAnOperatorAfterOneAttemptWhenCustodyServiceRefusesTheFeeRead() {
      // given
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willThrow(REFUSED);
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(1);
      then(refunds).should().refundUnrequested(EXCHANGE_ID, REASON, causeOf(REFUSED));
      then(refundPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAfterTenAttemptsWhenCustodyServiceStaysUnavailable() {
      // given
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willThrow(UNAVAILABLE);
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(10);
      then(refunds).should().refundUnrequested(EXCHANGE_ID, REASON, causeOf(UNAVAILABLE));
    }

    @Test
    void shouldWaitForTheRefundResultWhenAnEarlierAttemptRequestedTheRefund() {
      // given
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willThrow(UNAVAILABLE);
      given(refunds.refundUnrequested(EXCHANGE_ID, REASON, causeOf(UNAVAILABLE)))
        .willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
      screenTheDepositClear();
      settled(NOT_REFUNDED);

      // when
      environment.sleep(Duration.ofMinutes(15));
      await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, NOT_REFUNDED));

      // then
      then(refunds).should().applyRefund(EXCHANGE_ID, NOT_REFUNDED);
    }

    @Nested
    class WhenTheRefundStops {

      private static final String SECOND_ATTEMPT = REFUND + ":2";
      private static final TransferSignal SECOND_REFUNDED = new TransferSignal(SECOND_ATTEMPT,
        TransferOutcome.COMPLETED, SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());

      @BeforeEach
      void endTheCooldown() {
        endTheCooldownAtOnce();
      }

      @Test
      void shouldRefundUnderTheSecondReferenceOnARetryAfterAFailure() {
        // given
        given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SECOND_ATTEMPT, REFUND_TIMEOUT), 0));
        screenTheDepositClear();
        settled(NOT_REFUNDED);
        await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, NOT_REFUNDED));
        orderRecovery();
        settled(SECOND_REFUNDED);
        posted(REFUND_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(refunds).should().applyRefund(EXCHANGE_ID, SECOND_REFUNDED);
        then(cooldown).should().releaseAddress(EXCHANGE_ID);
      }

      @Test
      void shouldRequestTheRefundAgainOnARestartAfterItCouldNotBeRequested() {
        // given
        given(refunds.requestRefund(EXCHANGE_ID, REASON)).willThrow(REFUSED)
          .willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
        given(recovery.stopOf(EXCHANGE_ID)).willReturn(Exchange.Stage.REFUND_FAILED);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_FAILED)).willReturn(Recovery.restarted());
        screenTheDepositClear();
        await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().refundUnrequested(EXCHANGE_ID, REASON,
          causeOf(REFUSED)));
        orderRecovery();
        settled(REFUNDED);
        posted(REFUND_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(refunds).should(times(2)).requestRefund(EXCHANGE_ID, REASON);
        then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      }

      @Test
      void shouldWaitAgainForTheSameReferenceOnARetryAfterATimeout() {
        // given
        given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_FAILED)).willReturn(Recovery.retried(
          new ResultWait(REFUND, REFUND_TIMEOUT), 0));
        screenTheDepositClear();
        await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().requestRefund(EXCHANGE_ID, REASON));
        environment.sleep(REFUND_TIMEOUT.plusMinutes(1));
        await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().refundTimedOut(EXCHANGE_ID));
        orderRecovery();
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_FAILED));
        settled(REFUNDED);
        posted(REFUND_POSTING, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      }

      @Test
      void shouldCoolDownAfterARefusedRefundPostingAndCompleteOnceARetryPostsIt() {
        // given
        var secondPosting = REFUND_POSTING + ":2";
        given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(new ResultWait(REFUND, REFUND_TIMEOUT));
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_POSTING_FAILED)).willReturn(Recovery.retried(
          new ResultWait(secondPosting, POSTING_TIMEOUT), 0));
        screenTheDepositClear();
        settled(REFUNDED);
        posted(REFUND_POSTING, PostingOutcome.REFUSED);
        await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().releaseAddress(EXCHANGE_ID));
        environment.sleep(Duration.ofMinutes(1));
        var openAfterTheCooldown = status();
        orderRecovery();
        posted(secondPosting, PostingOutcome.POSTED);

        // when
        client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

        // then
        assertThat(openAfterTheCooldown).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
        then(refundPosting).should().applyRefundPosting(EXCHANGE_ID, secondPosting, PostingOutcome.POSTED);
      }
    }
  }

  @Nested
  class WhenNoRefundAddressIsOnFile {

    private static final String REFUND = refundReference(EXCHANGE_ID);
    private static final String REFUND_POSTING = refundPostingReference(EXCHANGE_ID);
    private static final ResultWait REFUND_WAIT = new ResultWait(REFUND, Duration.ofHours(2));
    private static final RefundReason REASON = RefundReason.AMOUNT_OUTSIDE_LIMITS;
    private static final TransferSignal REFUNDED = new TransferSignal(REFUND, TransferOutcome.COMPLETED,
      SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());

    @BeforeEach
    void checkTheAmountOutsideWithNoRefundAddress() {
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
      given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willReturn(now().plus(HOLDING_MOVE_DELAY));
      given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(REFUND_POSTING,
        POSTING_TIMEOUT));
    }

    @Test
    void shouldKeepWaitingInRefundPendingAnHourBeforeTheHoldingMoveIsDue() {
      // given
      screenTheDepositClear();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));

      // when
      environment.sleep(HOLDING_MOVE_DELAY.minusHours(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(1);
      then(holding).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldRequestTheRefundOnceTheAddressIsGivenThenPostItAndComplete() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(null, REFUND_WAIT);
      screenTheDepositClear();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
      refundAddressGiven();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(refunds, refundPosting);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should(inOrder).requestRefund(EXCHANGE_ID, REASON);
      then(refunds).should(inOrder).holdingMoveDueAt(EXCHANGE_ID);
      then(refunds).should(inOrder).requestRefund(EXCHANGE_ID, REASON);
      then(refunds).should(inOrder).applyRefund(EXCHANGE_ID, REFUNDED);
      then(refundPosting).should(inOrder).applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE,
        PostingOutcome.POSTED);
    }

    @Test
    void shouldRequestTheRefundWhenTheAddressWasGivenBeforeTheWorkflowAsked() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(null, REFUND_WAIT);
      screenTheDepositClear();
      refundAddressGiven();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
    }

    @Test
    void shouldCompleteWhenNothingIsSentOnceTheAddressIsGiven() {
      // given
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(null);
      screenTheDepositClear();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
      refundAddressGiven();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(2);
      then(refundPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldRequestTheRefundOnceForAnAddressSignalledTwice() {
      // given
      endTheCooldownAtOnce();
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(null, REFUND_WAIT);
      screenTheDepositClear();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
      refundAddressGiven();
      refundAddressGiven();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(2);
      then(refunds).should(times(1)).applyRefund(EXCHANGE_ID, REFUNDED);
    }

    @Test
    void shouldCompleteWithoutWaitingWhenNoRefundAddressIsWanted() {
      // given
      given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willReturn(null);
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(1);
      then(refundPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    private void refundAddressGiven() {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).refundAddressGiven();
    }
  }

  @Nested
  class WhenScreeningARefund {

    private static final String REFUND = refundReference(EXCHANGE_ID);
    private static final String REFUND_POSTING = refundPostingReference(EXCHANGE_ID);
    private static final ResultWait REFUND_WAIT = new ResultWait(REFUND, Duration.ofHours(2));
    private static final RefundReason REASON = RefundReason.AMOUNT_OUTSIDE_LIMITS;
    private static final String SECOND_SCREENING = refundScreeningReference(EXCHANGE_ID, 2);
    private static final RefundScreeningStart FIRST = RefundScreeningStart.screening(new ResultWait(
      REFUND_SCREENING, REFUND_SCREENING_TIMEOUT));
    private static final RefundScreeningStart SECOND = RefundScreeningStart.screening(new ResultWait(
      SECOND_SCREENING, REFUND_SCREENING_TIMEOUT));
    private static final TransferSignal REFUNDED = new TransferSignal(REFUND, TransferOutcome.COMPLETED,
      SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    private static final RuntimeException REFUSED = DependencyRefusedException.unusableAnswer("custody-service",
      "a network fee that is missing", null);

    @BeforeEach
    void checkTheAmountOutside() {
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
      given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(REFUND_POSTING,
        POSTING_TIMEOUT));
      willReturn(FIRST).given(refundScreening).requestRefundScreening(EXCHANGE_ID, REASON);
      endTheCooldownAtOnce();
    }

    @Test
    void shouldSendTheRefundOnlyOnceTheScreeningProceeds() {
      // given
      proceedsTo(REFUND_SCREENING, RefundScreeningEnd.refundRequested(REFUND_WAIT));
      screenTheDepositClear();
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(refundScreening).should().requestRefundScreening(EXCHANGE_ID, REASON));
      var waitedForTheDecision = invocationsOf(refundScreening, "applyRefundScreening");
      addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(refundScreening, refunds, refundPosting);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(waitedForTheDecision).isZero();
      then(refundScreening).should(inOrder).requestRefundScreening(EXCHANGE_ID, REASON);
      then(refundScreening).should(inOrder).applyRefundScreening(EXCHANGE_ID, REFUND_SCREENING,
        ScreeningDecision.PROCEED);
      then(refunds).should(inOrder).applyRefund(EXCHANGE_ID, REFUNDED);
      then(refundPosting).should(inOrder).applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE,
        PostingOutcome.POSTED);
      then(refunds).should(never()).requestRefund(EXCHANGE_ID, REASON);
    }

    @Test
    void shouldScreenAgainUnderTheNextReferenceOnARetryAfterARefusal() {
      // given
      proceedsTo(REFUND_SCREENING, ScreeningDecision.REFUSE, RefundScreeningEnd.stopped());
      proceedsTo(SECOND_SCREENING, RefundScreeningEnd.refundRequested(REFUND_WAIT));
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_SCREENING_FAILED)).willReturn(Recovery.retried(
        SECOND.resultWait(), 0));
      screenTheDepositClear();
      addressScreened(REFUND_SCREENING, ScreeningDecision.REFUSE);
      await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
        REFUND_SCREENING, ScreeningDecision.REFUSE));
      orderRecovery();
      addressScreened(SECOND_SCREENING, ScreeningDecision.PROCEED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refundScreening).should().applyRefundScreening(EXCHANGE_ID, SECOND_SCREENING, ScreeningDecision.PROCEED);
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
    }

    @Test
    void shouldScreenTheOperatorsAddressAfterARefusal() {
      // given
      willReturn(FIRST, SECOND).given(refundScreening).requestRefundScreening(EXCHANGE_ID, REASON);
      proceedsTo(REFUND_SCREENING, ScreeningDecision.REFUSE, RefundScreeningEnd.stopped());
      proceedsTo(SECOND_SCREENING, RefundScreeningEnd.refundRequested(REFUND_WAIT));
      screenTheDepositClear();
      addressScreened(REFUND_SCREENING, ScreeningDecision.REFUSE);
      await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
        REFUND_SCREENING, ScreeningDecision.REFUSE));
      refundAddressGiven();
      addressScreened(SECOND_SCREENING, ScreeningDecision.PROCEED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refundScreening).should(times(2)).requestRefundScreening(EXCHANGE_ID, REASON);
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      then(recovery).should(never()).carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_SCREENING_FAILED);
    }

    @Test
    void shouldStopForAnOperatorPastTheTimeoutAndStillApplyALateProceed() {
      // given
      proceedsTo(REFUND_SCREENING, RefundScreeningEnd.refundRequested(REFUND_WAIT));
      screenTheDepositClear();
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(refundScreening).should().requestRefundScreening(EXCHANGE_ID, REASON));
      environment.sleep(REFUND_SCREENING_TIMEOUT.plusMinutes(1));
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(refundScreening).should().refundScreeningTimedOut(EXCHANGE_ID, REFUND_SCREENING));
      environment.sleep(REFUND_SCREENING_TIMEOUT.multipliedBy(2));
      addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refundScreening).should(times(1)).refundScreeningTimedOut(EXCHANGE_ID, REFUND_SCREENING);
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
    }

    @Test
    void shouldSendNothingOnALateProceedForAnEarlierAddress() {
      // given
      willReturn(FIRST, SECOND).given(refundScreening).requestRefundScreening(EXCHANGE_ID, REASON);
      proceedsTo(SECOND_SCREENING, RefundScreeningEnd.refundRequested(REFUND_WAIT));
      screenTheDepositClear();
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(refundScreening).should().requestRefundScreening(EXCHANGE_ID, REASON));
      environment.sleep(REFUND_SCREENING_TIMEOUT.plusMinutes(1));
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(refundScreening).should().refundScreeningTimedOut(EXCHANGE_ID, REFUND_SCREENING));
      refundAddressGiven();
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(refundScreening).should(times(2)).requestRefundScreening(EXCHANGE_ID, REASON));

      // when
      addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);

      // then
      environment.sleep(Duration.ofMinutes(1));
      then(refundScreening).should(never()).applyRefundScreening(EXCHANGE_ID, REFUND_SCREENING,
        ScreeningDecision.PROCEED);
      then(refunds).should(never()).applyRefund(eq(EXCHANGE_ID), any());
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldStopInRefundFailedWhenTheFeeCannotBeReadOnAProceed() {
      // given
      willThrow(REFUSED).given(refundScreening).applyRefundScreening(EXCHANGE_ID, REFUND_SCREENING,
        ScreeningDecision.PROCEED);
      screenTheDepositClear();
      addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should().refundUnrequested(EXCHANGE_ID, REASON, causeOf(REFUSED));
      then(refundScreening).should(times(1)).applyRefundScreening(EXCHANGE_ID, REFUND_SCREENING,
        ScreeningDecision.PROCEED);
      then(refunds).should(never()).applyRefund(eq(EXCHANGE_ID), any());
    }

    @Test
    void shouldScreenTheAddressGivenToClaimTheRefund() {
      // given
      given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willReturn(now().plus(HOLDING_MOVE_DELAY));
      willReturn(RefundScreeningStart.none(), FIRST).given(refundScreening).requestRefundScreening(EXCHANGE_ID,
        REASON);
      proceedsTo(REFUND_SCREENING, RefundScreeningEnd.refundRequested(REFUND_WAIT));
      screenTheDepositClear();
      await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
      refundAddressGiven();
      addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refundScreening).should(times(2)).requestRefundScreening(EXCHANGE_ID, REASON);
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      then(holding).shouldHaveNoInteractions();
    }

    @Test
    void shouldScreenAgainBeforeRetryingAFailedRefund() {
      // given
      var secondAttempt = new ResultWait(REFUND + ":2", Duration.ofHours(2));
      var notRefunded = new TransferSignal(REFUND, TransferOutcome.FAILED, null, null, null);
      var refundedOnRetry = new TransferSignal(secondAttempt.reference(), TransferOutcome.COMPLETED,
        SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
      willReturn(FIRST, SECOND).given(refundScreening).requestRefundScreening(EXCHANGE_ID, REASON);
      proceedsTo(REFUND_SCREENING, RefundScreeningEnd.refundRequested(REFUND_WAIT));
      proceedsTo(SECOND_SCREENING, RefundScreeningEnd.refundRequested(secondAttempt));
      given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_FAILED)).willReturn(Recovery.restarted());
      screenTheDepositClear();
      addressScreened(REFUND_SCREENING, ScreeningDecision.PROCEED);
      settled(notRefunded);
      await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, notRefunded));
      orderRecovery();
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(refundScreening).should(times(2)).requestRefundScreening(EXCHANGE_ID, REASON));
      var sentBeforeTheScreening = invocationsOf(refunds, "applyRefund");
      addressScreened(SECOND_SCREENING, ScreeningDecision.PROCEED);
      settled(refundedOnRetry);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(sentBeforeTheScreening).isEqualTo(1);
      then(refundScreening).should().applyRefundScreening(EXCHANGE_ID, SECOND_SCREENING, ScreeningDecision.PROCEED);
      then(refunds).should().applyRefund(EXCHANGE_ID, refundedOnRetry);
    }

    private void proceedsTo(String reference, RefundScreeningEnd end) {
      proceedsTo(reference, ScreeningDecision.PROCEED, end);
    }

    private void proceedsTo(String reference, ScreeningDecision decision, RefundScreeningEnd end) {
      willReturn(end).given(refundScreening).applyRefundScreening(EXCHANGE_ID, reference, decision);
    }

    private void refundAddressGiven() {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).refundAddressGiven();
    }

    private void addressScreened(String reference, ScreeningDecision decision) {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString())
        .addressScreened(new AddressScreeningSignal(reference, decision));
    }
  }

  @Nested
  class WhenTheHoldingMoveIsDue {

    private static final RefundReason REASON = RefundReason.AMOUNT_OUTSIDE_LIMITS;
    private static final String MOVE = holdingMoveReference(EXCHANGE_ID);
    private static final ResultWait MOVE_WAIT = new ResultWait(MOVE, Duration.ofHours(2));
    private static final String MOVE_POSTING = holdingPostingReference(EXCHANGE_ID);
    private static final TransferSignal MOVED = new TransferSignal(MOVE, TransferOutcome.COMPLETED,
      SOME_HOLDING_MOVE_HASH, SOME_HOLDING_MOVE_NETWORK_FEE.value(), SOME_HOLDING_MOVE_NETWORK_FEE.asset());
    private static final TransferSignal NOT_MOVED = new TransferSignal(MOVE, TransferOutcome.FAILED, null, null, null);
    private static final String REFUND = holdingRefundReference(EXCHANGE_ID);
    private static final ResultWait REFUND_WAIT = new ResultWait(REFUND, Duration.ofHours(2));
    private static final String REFUND_POSTING = refundPostingReference(EXCHANGE_ID);
    private static final TransferSignal REFUNDED = new TransferSignal(REFUND, TransferOutcome.COMPLETED,
      SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    private static final RuntimeException UNAVAILABLE = DependencyUnavailableException.of("custody-service", 503,
      new IllegalStateException("503 from custody-service"));

    @BeforeEach
    void waitInRefundPending() {
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
      given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willReturn(now().plus(HOLDING_MOVE_DELAY));
      given(refunds.requestRefund(EXCHANGE_ID, REASON)).willReturn(null, REFUND_WAIT);
      given(holdingPosting.requestHoldingPosting(EXCHANGE_ID)).willReturn(new ResultWait(MOVE_POSTING,
        POSTING_TIMEOUT));
      given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(REFUND_POSTING,
        POSTING_TIMEOUT));
    }

    @Test
    void shouldRequestTheMoveWhenTheDelayEnds() {
      // given
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
      screenTheDepositClear();
      awaitRefundPending();

      // when
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));

      // then
      then(holding).should().requestMove(EXCHANGE_ID);
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Test
    void shouldRefundWithoutAMoveWhenTheAddressIsGivenBeforeTheDelayEnds() {
      // given
      endTheCooldownAtOnce();
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.minusHours(1));
      refundAddressGiven();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(holding).shouldHaveNoInteractions();
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      then(cooldown).should().releaseAddress(EXCHANGE_ID);
    }

    @Test
    void shouldRefundTheAddressOnFileWhenTheDelayEnds() {
      // given
      endTheCooldownAtOnce();
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.addressOnFile());
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(2);
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      then(holdingPosting).shouldHaveNoInteractions();
      then(cooldown).should(times(1)).startCooldown(EXCHANGE_ID);
    }

    @Test
    void shouldCoolDownAndCompleteWhenNothingCanBeMoved() {
      // given
      endTheCooldownAtOnce();
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.nothingToMove());
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(cooldown).should().releaseAddress(EXCHANGE_ID);
      then(holdingPosting).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorWhenTheMoveCannotBeRequested() {
      // given
      given(holding.requestMove(EXCHANGE_ID)).willThrow(UNAVAILABLE);
      given(holding.moveUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE))).willReturn(HoldingMoveStart.stopped());
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(holding, "requestMove")).isEqualTo(ExchangeWorkflowImpl.REFUND_REQUEST_ATTEMPTS);
      then(holding).should().moveUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE));
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldWaitForTheMoveAnEarlierAttemptRequested() {
      // given
      given(holding.requestMove(EXCHANGE_ID)).willThrow(UNAVAILABLE);
      given(holding.moveUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE))).willReturn(HoldingMoveStart.requested(
        MOVE_WAIT));
      given(holding.applyMove(EXCHANGE_ID, MOVED)).willReturn(true);
      given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(COOLDOWN));
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
      environment.sleep(Duration.ofMinutes(15));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(holding).should().moveUnrequested(EXCHANGE_ID,
        causeOf(UNAVAILABLE)));

      // when
      settled(MOVED);

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(holding).should().applyMove(EXCHANGE_ID, MOVED));
      then(holdingPosting).should().requestHoldingPosting(EXCHANGE_ID);
    }

    @Test
    void shouldStopForAnOperatorWhenTheMoveFails() {
      // given
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
      settled(NOT_MOVED);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().applyMove(EXCHANGE_ID, NOT_MOVED));

      // then
      then(holding).should().applyMove(EXCHANGE_ID, NOT_MOVED);
      then(holdingPosting).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldRecordTheMoveTimeoutAndApplyALateResult() {
      // given
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
      given(holding.applyMove(EXCHANGE_ID, MOVED)).willReturn(true);
      given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(COOLDOWN));
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(holding).should().requestMove(EXCHANGE_ID));
      environment.sleep(MOVE_WAIT.timeout().plusSeconds(1));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(holding).should().moveTimedOut(EXCHANGE_ID));

      // when
      settled(MOVED);
      posted(MOVE_POSTING, PostingOutcome.POSTED);

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
      then(holding).should().applyMove(EXCHANGE_ID, MOVED);
      then(holdingPosting).should().applyHoldingPosting(EXCHANGE_ID, PostingOutcome.POSTED);
    }

    @Test
    void shouldReleaseTheAddressAndKeepWaitingForTheClaim() {
      // given
      moveAndPost();

      // when
      environment.sleep(COOLDOWN.plusDays(1));

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(cooldown).should().releaseAddress(EXCHANGE_ID));
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(1);
    }

    @Test
    void shouldRefundAClaimThirtyDaysAfterTheReleaseFromTheHoldingWalletWithNoSecondCooldown() {
      // given
      moveAndPost();
      environment.sleep(COOLDOWN.plusDays(30));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(cooldown).should().releaseAddress(EXCHANGE_ID));
      refundAddressGiven();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      then(refundPosting).should().applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE, PostingOutcome.POSTED);
      then(cooldown).should(times(1)).startCooldown(EXCHANGE_ID);
      then(cooldown).should(times(1)).releaseAddress(EXCHANGE_ID);
    }

    @Test
    void shouldRefundAClaimDuringTheCooldownThenCompleteOnceTheAddressIsReleased() {
      // given
      moveAndPost();
      environment.sleep(Duration.ofDays(2));
      refundAddressGiven();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refundPosting).should().applyRefundPosting(EXCHANGE_ID, REFUND_POSTING_REFERENCE,
          PostingOutcome.POSTED));
      var releasesBefore = invocationsOf(cooldown, "releaseAddress");

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(releasesBefore).isZero();
      then(cooldown).should(times(1)).startCooldown(EXCHANGE_ID);
      then(cooldown).should(times(1)).releaseAddress(EXCHANGE_ID);
    }

    @Test
    void shouldRefundAnAddressGivenDuringTheMoveOnceItIsPosted() {
      // given
      endTheCooldownAtOnce();
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
      given(holding.applyMove(EXCHANGE_ID, MOVED)).willReturn(true);
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(holding).should().requestMove(EXCHANGE_ID));
      refundAddressGiven();
      settled(MOVED);
      posted(MOVE_POSTING, PostingOutcome.POSTED);
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);
      InOrder inOrder = Mockito.inOrder(holdingPosting, cooldown, refunds);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(holdingPosting).should(inOrder).applyHoldingPosting(EXCHANGE_ID, PostingOutcome.POSTED);
      then(cooldown).should(inOrder).startCooldown(EXCHANGE_ID);
      then(refunds).should(inOrder).requestRefund(EXCHANGE_ID, REASON);
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
    }

    @Test
    void shouldGoOnPastTheMovePostingTimeoutAndApplyALateResult() {
      // given
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
      given(holding.applyMove(EXCHANGE_ID, MOVED)).willReturn(true);
      given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(COOLDOWN));
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(holding).should().requestMove(EXCHANGE_ID));
      settled(MOVED);
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(holdingPosting).should().requestHoldingPosting(EXCHANGE_ID));
      environment.sleep(POSTING_TIMEOUT.plusSeconds(1));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));

      // when
      posted(MOVE_POSTING, PostingOutcome.POSTED);

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(holdingPosting).should().applyHoldingPosting(EXCHANGE_ID, PostingOutcome.POSTED));
      then(holdingPosting).should().holdingPostingTimedOut(EXCHANGE_ID);
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    }

    @Nested
    class WhenTheMoveStops {

      private static final String SECOND_MOVE = MOVE + ":2";
      private static final TransferSignal SECOND_MOVED = new TransferSignal(SECOND_MOVE, TransferOutcome.COMPLETED,
        SOME_HOLDING_MOVE_HASH, SOME_HOLDING_MOVE_NETWORK_FEE.value(), SOME_HOLDING_MOVE_NETWORK_FEE.asset());
      private static final RuntimeException MOVE_REFUSED = DependencyRefusedException.unusableAnswer(
        "custody-service", "a network fee that is missing", null);

      @BeforeEach
      void coolDownForAWeek() {
        given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(COOLDOWN));
      }

      @Test
      void shouldMoveUnderTheSecondReferenceOnARetryAfterAFailure() {
        // given
        given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
        given(holding.applyMove(EXCHANGE_ID, SECOND_MOVED)).willReturn(true);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.HOLDING_MOVE_FAILED)).willReturn(Recovery.retried(
          new ResultWait(SECOND_MOVE, MOVE_WAIT.timeout()), 0));
        failTheMove();
        orderRecovery();

        // when
        settled(SECOND_MOVED);

        // then
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(holdingPosting).should().requestHoldingPosting(EXCHANGE_ID));
        then(holding).should().applyMove(EXCHANGE_ID, SECOND_MOVED);
      }

      @Test
      void shouldRequestTheMoveAgainOnARestartAfterItCouldNotBeRequested() {
        // given
        given(holding.requestMove(EXCHANGE_ID)).willThrow(MOVE_REFUSED)
          .willReturn(HoldingMoveStart.requested(MOVE_WAIT));
        given(holding.moveUnrequested(eq(EXCHANGE_ID), any())).willReturn(HoldingMoveStart.stopped());
        given(holding.applyMove(EXCHANGE_ID, MOVED)).willReturn(true);
        given(recovery.stopOf(EXCHANGE_ID)).willReturn(Exchange.Stage.HOLDING_MOVE_FAILED);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.HOLDING_MOVE_FAILED)).willReturn(Recovery.restarted());
        screenTheDepositClear();
        awaitRefundPending();
        environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
        await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().moveUnrequested(eq(EXCHANGE_ID), any()));
        orderRecovery();
        await().atMost(PATIENCE).untilAsserted(() -> then(holding).should(times(2)).requestMove(EXCHANGE_ID));

        // when
        settled(MOVED);

        // then
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(holdingPosting).should().requestHoldingPosting(EXCHANGE_ID));
      }

      @Test
      void shouldRefundFromTheDepositAddressWhenAnAddressComesAfterAFailedMove() {
        // given
        given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
        failTheMove();

        // when
        refundAddressGiven();

        // then
        await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should(times(2)).requestRefund(EXCHANGE_ID,
          REASON));
        then(holdingPosting).shouldHaveNoInteractions();
        then(recovery).should(never()).carryOut(EXCHANGE_ID, Exchange.Stage.HOLDING_MOVE_FAILED);
      }

      @Test
      void shouldRefundFromTheHoldingWalletWhenAnAddressComesWhileATimedOutMoveLands() {
        // given
        given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
        given(holding.applyMove(EXCHANGE_ID, MOVED)).willReturn(true);
        screenTheDepositClear();
        awaitRefundPending();
        environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
        await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().requestMove(EXCHANGE_ID));
        environment.sleep(MOVE_WAIT.timeout().plusMinutes(1));
        await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().moveTimedOut(EXCHANGE_ID));
        refundAddressGiven();
        environment.sleep(Duration.ofMinutes(1));
        then(refunds).should(times(1)).requestRefund(EXCHANGE_ID, REASON);

        // when
        settled(MOVED);
        posted(MOVE_POSTING, PostingOutcome.POSTED);

        // then
        await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should(times(2)).requestRefund(EXCHANGE_ID,
          REASON));
        then(holdingPosting).should().applyHoldingPosting(EXCHANGE_ID, PostingOutcome.POSTED);
      }

      @Test
      void shouldWaitForAnOrderWhileNoAddressIsReleasedAfterAFailedMove() {
        // given
        given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
        given(holding.applyMove(EXCHANGE_ID, SECOND_MOVED)).willReturn(true);
        given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.HOLDING_MOVE_FAILED)).willReturn(Recovery.none(),
          Recovery.retried(new ResultWait(SECOND_MOVE, MOVE_WAIT.timeout()), 0));
        failTheMove();
        orderRecovery();
        await().atMost(PATIENCE).untilAsserted(() -> then(recovery).should()
          .carryOut(EXCHANGE_ID, Exchange.Stage.HOLDING_MOVE_FAILED));
        orderRecovery();

        // when
        settled(SECOND_MOVED);

        // then
        await().atMost(PATIENCE)
          .untilAsserted(() -> then(holdingPosting).should().requestHoldingPosting(EXCHANGE_ID));
        then(refunds).should(times(1)).requestRefund(EXCHANGE_ID, REASON);
      }

      private void failTheMove() {
        screenTheDepositClear();
        awaitRefundPending();
        environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
        await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().requestMove(EXCHANGE_ID));
        settled(NOT_MOVED);
        await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().applyMove(EXCHANGE_ID, NOT_MOVED));
      }
    }

    private void moveAndPost() {
      given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(MOVE_WAIT));
      given(holding.applyMove(EXCHANGE_ID, MOVED)).willReturn(true);
      given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(COOLDOWN));
      screenTheDepositClear();
      awaitRefundPending();
      environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(holding).should().requestMove(EXCHANGE_ID));
      settled(MOVED);
      posted(MOVE_POSTING, PostingOutcome.POSTED);
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    }

    private void awaitRefundPending() {
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
    }

    private void refundAddressGiven() {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).refundAddressGiven();
    }
  }

  @Nested
  class WhenTheEstimateDrifted {

    private static final Duration APPROVAL_TIMEOUT = Duration.ofHours(24);
    private static final String REFUND = refundReference(EXCHANGE_ID);
    private static final String REFUND_POSTING = refundPostingReference(EXCHANGE_ID);
    private static final ResultWait REFUND_WAIT = new ResultWait(REFUND, Duration.ofHours(2));
    private static final TransferSignal REFUNDED = new TransferSignal(REFUND, TransferOutcome.COMPLETED,
      SOME_REFUND_HASH, SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    private static final RuntimeException REFUSED = VenueServiceClientException.refused("funding address query", 400,
      "CSW-VEN-0001", "Unsupported asset", new IllegalStateException("400 from venue-service"));

    @BeforeEach
    void checkADrift() {
      given(sweep.checkAmountReceived(EXCHANGE_ID))
        .willReturn(AmountCheckResult.drifted(now().plus(APPROVAL_TIMEOUT)));
    }

    @Test
    void shouldSweepOnceTheGuestApproves() {
      // given
      given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.APPROVED);
      screenTheDepositClear();
      awaitTheCheck();
      approvalAnswered();
      InOrder inOrder = Mockito.inOrder(sweep, approvals);

      // when
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));

      // then
      then(sweep).should(inOrder).checkAmountReceived(EXCHANGE_ID);
      then(approvals).should(inOrder).closeApproval(EXCHANGE_ID);
      then(sweep).should(inOrder).requestSweep(EXCHANGE_ID);
      then(refunds).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefundTheDepositOnceTheGuestDeclines() {
      // given
      given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.DECLINED);
      screenTheDepositClear();
      awaitTheCheck();
      approvalAnswered();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(refunds).should().requestRefund(EXCHANGE_ID, RefundReason.ESTIMATE_DECLINED);
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
    }

    @Test
    void shouldRefundTheDepositWhenNoAnswerComesByTheDeadline() {
      // given
      given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.TIMED_OUT);
      screenTheDepositClear();

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      then(approvals).should().closeApproval(EXCHANGE_ID);
      then(refunds).should().requestRefund(EXCHANGE_ID, RefundReason.APPROVAL_TIMED_OUT);
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
    }

    @Test
    void shouldRequestNothingAnHourBeforeTheDeadline() {
      // given
      screenTheDepositClear();
      awaitTheCheck();

      // when
      environment.sleep(APPROVAL_TIMEOUT.minusHours(1));

      // then
      assertThat(status()).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
      then(approvals).shouldHaveNoInteractions();
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
      then(refunds).shouldHaveNoInteractions();
    }

    @Test
    void shouldFollowAnAnswerOnFileWhenTheDeadlineComesWithNoSignal() {
      // given
      given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.APPROVED);
      screenTheDepositClear();
      awaitTheCheck();

      // when
      environment.sleep(APPROVAL_TIMEOUT.plusMinutes(1));

      // then
      await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> then(sweep).should().requestSweep(EXCHANGE_ID));
      then(refunds).shouldHaveNoInteractions();
    }

    @Test
    void shouldIgnoreAnAnswerSignalledOnceTheWaitIsClosed() {
      // given
      given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.TIMED_OUT);
      given(refunds.requestRefund(EXCHANGE_ID, RefundReason.APPROVAL_TIMED_OUT)).willReturn(REFUND_WAIT);
      screenTheDepositClear();
      awaitTheCheck();
      environment.sleep(APPROVAL_TIMEOUT.plusMinutes(1));
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().requestRefund(EXCHANGE_ID, RefundReason.APPROVAL_TIMED_OUT));
      approvalAnswered();

      // when
      settled(REFUNDED);

      // then
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED));
      then(approvals).should(times(1)).closeApproval(EXCHANGE_ID);
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
    }

    @Test
    void shouldStopForAnOperatorWhenTheFundingAddressCannotBeReadAfterTheApproval() {
      // given
      given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.APPROVED);
      given(sweep.requestSweep(EXCHANGE_ID)).willThrow(REFUSED);
      screenTheDepositClear();
      awaitTheCheck();
      approvalAnswered();

      // when
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(REFUSED)));

      // then
      then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(REFUSED));
      then(refunds).shouldHaveNoInteractions();
    }

    @Test
    void shouldWaitForTheRefundAddressAfterADeclineWithNoneOnFile() {
      // given
      endTheCooldownAtOnce();
      given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.DECLINED);
      given(refunds.requestRefund(EXCHANGE_ID, RefundReason.ESTIMATE_DECLINED)).willReturn(null, REFUND_WAIT);
      given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willReturn(now().plus(HOLDING_MOVE_DELAY));
      given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(REFUND_POSTING,
        POSTING_TIMEOUT));
      screenTheDepositClear();
      awaitTheCheck();
      approvalAnswered();
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).refundAddressGiven();
      settled(REFUNDED);
      posted(REFUND_POSTING, PostingOutcome.POSTED);

      // when
      client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

      // then
      assertThat(invocationsOf(refunds, "requestRefund")).isEqualTo(2);
      then(refunds).should().applyRefund(EXCHANGE_ID, REFUNDED);
      then(cooldown).should().releaseAddress(EXCHANGE_ID);
    }

    private void awaitTheCheck() {
      await().atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> then(sweep).should().checkAmountReceived(EXCHANGE_ID));
    }

    private void approvalAnswered() {
      client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).approvalAnswered();
    }
  }

  @Nested
  class WhenTheLimitsCannotBeRead {

    private static final RuntimeException REFUSED = VenueServiceClientException.refused("quote query", 400,
      "CSW-VEN-0001", "Unsupported pair", new IllegalStateException("400 from venue-service"));
    private static final RuntimeException UNAVAILABLE = VenueServiceServerException.of(503,
      new IllegalStateException("503 from venue-service"));

    @Test
    void shouldStopForAnOperatorAfterOneAttemptWhenVenueServiceRefusesTheRead() {
      // given
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willThrow(REFUSED);
      screenTheDepositClear();

      // when
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(REFUSED)));

      // then
      assertThat(invocationsOf(sweep, "checkAmountReceived")).isEqualTo(1);
      then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(REFUSED));
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
      then(refunds).shouldHaveNoInteractions();
      then(cooldown).shouldHaveNoInteractions();
    }

    @Test
    void shouldStopForAnOperatorAfterTenAttemptsWhenVenueServiceStaysUnavailable() {
      // given
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willThrow(UNAVAILABLE);
      screenTheDepositClear();

      // when
      environment.sleep(Duration.ofMinutes(15));
      await().atMost(PATIENCE)
        .untilAsserted(() -> then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE)));

      // then
      assertThat(invocationsOf(sweep, "checkAmountReceived")).isEqualTo(10);
      then(sweep).should().sweepUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE));
      then(sweep).should(never()).requestSweep(EXCHANGE_ID);
    }

    @Test
    void shouldSweepWhenVenueServiceAnswersWithinTheBound() {
      // given
      given(sweep.checkAmountReceived(EXCHANGE_ID)).willThrow(UNAVAILABLE, UNAVAILABLE)
        .willReturn(AmountCheckResult.of(AmountCheck.WITHIN_LIMITS));
      screenTheDepositClear();
      settled(FAILED);

      // when
      await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, FAILED));

      // then
      assertThat(invocationsOf(sweep, "checkAmountReceived")).isEqualTo(3);
      then(sweep).should().applySweep(EXCHANGE_ID, FAILED);
      then(sweep).should(never()).sweepUnrequested(EXCHANGE_ID, causeOf(UNAVAILABLE));
    }
  }

  private void screenTheDepositClear() {
    given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
    start(now().plus(Duration.ofHours(24)));
    signal(seenDeposit(2));
    posted(POSTING_REFERENCE, PostingOutcome.POSTED);
    screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
  }

  private static long invocationsOf(Object mock, String method) {
    return Mockito.mockingDetails(mock).getInvocations().stream()
      .filter(invocation -> invocation.getMethod().getName().equals(method))
      .count();
  }

  private static String causeOf(RuntimeException exception) {
    return "message='" + exception.getMessage() + "', type='" + exception.getClass().getName()
      + "', nonRetryable=false";
  }

  @Test
  void shouldApplyResultsThatArriveBeforeTheirWait() {
    // given
    given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
    var orderFailed = new VenueOrderSignal(venueOrderReference(EXCHANGE_ID, 1), VenueOrderOutcome.FAILED, null, null,
      null, null, null, null, null, null, "refused");
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(venueOrderReference(EXCHANGE_ID, 1),
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, orderFailed)).willReturn(ConversionStep.STOP);
    start(now().plus(Duration.ofHours(24)));
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).venueOrderSettled(orderFailed);
    posted(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
    credited(CREDIT_REFERENCE);
    settled(COMPLETED);
    screened(SCREENING_REFERENCE, ScreeningDecision.PROCEED);
    posted(POSTING_REFERENCE, PostingOutcome.POSTED);
    signal(seenDeposit(2));

    // when
    await().atMost(Duration.ofSeconds(10))
      .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, orderFailed));

    // then
    then(posting).should().applyPosting(EXCHANGE_ID, POSTING_REFERENCE, PostingOutcome.POSTED);
    then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.PROCEED);
    then(sweep).should().applySweep(EXCHANGE_ID, COMPLETED);
    then(venueCredit).should().applyVenueCredit(EXCHANGE_ID);
    then(sweepPosting).should().applySweepPosting(EXCHANGE_ID, SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED);
  }

  private void awaitTheHold(ScreeningDecision decision) {
    await().atMost(PATIENCE).untilAsserted(() -> then(screening).should().applyScreening(EXCHANGE_ID, decision));
  }

  private void awaitTheFirstOrder() {
    await().atMost(Duration.ofSeconds(10))
      .untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 1));
  }

  private void orderRecovery() {
    client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString()).recoveryOrdered();
  }

  private void endTheCooldownAtOnce() {
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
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

  private long cooldownsStarted() {
    return Mockito.mockingDetails(cooldown).getInvocations().stream()
      .filter(invocation -> invocation.getMethod().getName().equals("startCooldown"))
      .count();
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

  private record Ending(WorkflowExecutionStatus status, long expiries, long depositsRecorded, long cooldownsStarted) {
  }

  private record Cooling(WorkflowExecutionStatus status, long releases) {
  }

  private record Expiries(long beforeDeadline, long atDeadline) {
  }

  private record Calls(long depositsRecorded, long dropsApplied) {
  }
}
