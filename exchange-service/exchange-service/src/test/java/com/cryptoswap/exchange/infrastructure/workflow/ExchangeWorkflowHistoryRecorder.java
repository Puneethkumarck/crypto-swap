package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSignal;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveReference;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostingReference;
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
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.common.model.Asset;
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
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackPostingEnd;
import com.cryptoswap.exchange.domain.exchange.model.core.SellBackSettlement;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionResponse;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mapstruct.factory.Mappers;

@EnabledIfSystemProperty(named = ExchangeWorkflowHistoryRecorder.RECORD, matches = "true")
class ExchangeWorkflowHistoryRecorder {

  static final String RECORD = "workflowHistories.record";
  static final String DIRECTORY = "workflowHistories.directory";
  static final String IDENTITY = "exchange-workflow-history-recorder";

  private static final String TASK_QUEUE = "exchange-workflow-history-recorder";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final DepositSignalMapper MAPPER = Mappers.getMapper(DepositSignalMapper.class);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofDays(7);
  private static final Duration HOLDING_MOVE_DELAY = Duration.ofDays(7);
  private static final Duration APPROVAL_TIMEOUT = Duration.ofHours(24);
  private static final Duration DEPOSIT_WINDOW = Duration.ofHours(24);
  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final Duration POSTING_TIMEOUT = Duration.ofMinutes(20);
  private static final String POSTING_REFERENCE = postingReference(EXCHANGE_ID);
  private static final String SCREENING_REFERENCE = screeningReference(EXCHANGE_ID);
  private static final String SWEEP_REFERENCE = sweepReference(EXCHANGE_ID);
  private static final String CREDIT_REFERENCE = venueCreditReference(EXCHANGE_ID);
  private static final String SWEEP_POSTING_REFERENCE = sweepPostingReference(EXCHANGE_ID);
  private static final String VENUE_ORDER_REFERENCE = venueOrderReference(EXCHANGE_ID, 1);
  private static final TransferSignal SWEPT = new TransferSignal(SWEEP_REFERENCE, TransferOutcome.COMPLETED,
    SOME_SWEEP_HASH, SOME_SWEEP_FEE.value(), SOME_SWEEP_FEE.asset());
  private static final VenueOrderSignal ORDER_FILLED = new VenueOrderSignal(VENUE_ORDER_REFERENCE,
    VenueOrderOutcome.COMPLETED, "12569099453", Asset.BTC,
    new BigDecimal("0.5"), new BigDecimal("0"), new BigDecimal("0"),
    Asset.ETH, new BigDecimal("8.1234"), new BigDecimal("0.0081234"),
    null);
  private static final String SELL_BACK_REFERENCE = venueOrderReference(EXCHANGE_ID, 2);
  private static final String SELL_BACK_POSTING_REFERENCE = venueOrderPostingReference(EXCHANGE_ID, 2);
  private static final String RETURN_REFERENCE = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
  private static final String RETURN_POSTING_REFERENCE = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
  private static final PayoutSignal NOT_PAID_OUT = new PayoutSignal(payoutReference(EXCHANGE_ID),
    PayoutOutcome.FAILED, Asset.ETH, new BigDecimal("8.1152766"), null, null, null, "refused");
  private static final VenueOrderSignal SOLD_BACK = new VenueOrderSignal(SELL_BACK_REFERENCE,
    VenueOrderOutcome.COMPLETED, "12569099455", Asset.ETH, new BigDecimal("8.1152766"), new BigDecimal("0"),
    new BigDecimal("0"), Asset.BTC, new BigDecimal("0.49"), new BigDecimal("0.0005"), null);
  private static final PayoutSignal RETURNED = new PayoutSignal(RETURN_REFERENCE, PayoutOutcome.COMPLETED,
    Asset.BTC, new BigDecimal("0.5"), "b6ae22b3aa844210a7041aee7589627c", SOME_SWEEP_HASH,
    new BigDecimal("0.00002"), null);
  private static final VenueOrderSignal ORDER_REFUSED = new VenueOrderSignal(VENUE_ORDER_REFERENCE,
    VenueOrderOutcome.FAILED, null, null, null, null, null, null, null, null, "refused");

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private DepositActivities activities;
  private SweepActivities sweep;
  private VenueOrderActivities venueOrders;
  private RefundActivities refunds;
  private ScreeningActivities screening;
  private ApprovalActivities approvals;
  private SweepPostingActivities sweepPosting;
  private VenueOrderPostingActivities venueOrderPosting;
  private PayoutActivities payouts;
  private CooldownActivities cooldown;
  private RecoveryActivities recovery;
  private ReturnActivities returns;
  private RefundPostingActivities refundPosting;
  private HoldingActivities holding;
  private HoldingPostingActivities holdingPosting;
  private RefundScreeningActivities refundScreening;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance(TestEnvironmentOptions.newBuilder()
      .setWorkflowClientOptions(WorkflowClientOptions.newBuilder().setIdentity(IDENTITY).build())
      .build());
    activities = mock(DepositActivities.class, withSettings().withoutAnnotations());
    var posting = mock(PostingActivities.class, withSettings().withoutAnnotations());
    screening = mock(ScreeningActivities.class, withSettings().withoutAnnotations());
    sweep = mock(SweepActivities.class, withSettings().withoutAnnotations());
    var venueCredit = mock(VenueCreditActivities.class, withSettings().withoutAnnotations());
    sweepPosting = mock(SweepPostingActivities.class, withSettings().withoutAnnotations());
    venueOrderPosting = mock(VenueOrderPostingActivities.class, withSettings().withoutAnnotations());
    payouts = mock(PayoutActivities.class, withSettings().withoutAnnotations());
    cooldown = mock(CooldownActivities.class, withSettings().withoutAnnotations());
    recovery = mock(RecoveryActivities.class, withSettings().withoutAnnotations());
    returns = mock(ReturnActivities.class, withSettings().withoutAnnotations());
    venueOrders = mock(VenueOrderActivities.class, withSettings().withoutAnnotations());
    refunds = mock(RefundActivities.class, withSettings().withoutAnnotations());
    approvals = mock(ApprovalActivities.class, withSettings().withoutAnnotations());
    refundPosting = mock(RefundPostingActivities.class, withSettings().withoutAnnotations());
    holding = mock(HoldingActivities.class, withSettings().withoutAnnotations());
    holdingPosting = mock(HoldingPostingActivities.class, withSettings().withoutAnnotations());
    refundScreening = mock(RefundScreeningActivities.class, withSettings().withoutAnnotations());
    given(activities.recordDeposit(EXCHANGE_ID, depositSignal(2))).willReturn(DepositProgress.CONFIRMED);
    given(posting.requestPosting(EXCHANGE_ID)).willReturn(new ResultWait(POSTING_REFERENCE, POSTING_TIMEOUT));
    given(screening.requestScreening(EXCHANGE_ID)).willReturn(new ResultWait(SCREENING_REFERENCE,
      Duration.ofMinutes(30)));
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.WITHIN_LIMITS));
    given(sweep.requestSweep(EXCHANGE_ID)).willReturn(new ResultWait(SWEEP_REFERENCE, Duration.ofHours(2)));
    given(venueCredit.requestVenueCredit(EXCHANGE_ID)).willReturn(new ResultWait(CREDIT_REFERENCE,
      Duration.ofHours(3)));
    given(sweepPosting.requestSweepPosting(EXCHANGE_ID)).willReturn(new ResultWait(SWEEP_POSTING_REFERENCE,
      POSTING_TIMEOUT));
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities, posting, screening, sweep, venueCredit, sweepPosting,
      venueOrders, venueOrderPosting, payouts,
      mock(PayoutPostingActivities.class, withSettings().withoutAnnotations()), refunds, refundPosting,
      approvals, cooldown,
      holding, holdingPosting, recovery, returns, refundScreening);
    environment.start();
    client = environment.getWorkflowClient();
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Test
  void shouldRecordASweepPostingRefusedThenRetried() throws IOException {
    // given
    var secondAttempt = SWEEP_POSTING_REFERENCE + ":2";
    var orderPosting = venueOrderPostingReference(EXCHANGE_ID, 1);
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_POSTING_FAILED)).willReturn(Recovery.retried(
      new ResultWait(secondAttempt, POSTING_TIMEOUT), 0));
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_FILLED)).willReturn(ConversionStep.POST_THEN_END);
    given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 1)).willReturn(new ResultWait(orderPosting,
      POSTING_TIMEOUT));
    given(payouts.requestPayout(EXCHANGE_ID)).willReturn(new ResultWait(payoutReference(EXCHANGE_ID),
      Duration.ofHours(2)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED));
    await().atMost(PATIENCE).untilAsserted(() -> then(sweepPosting).should().applySweepPosting(EXCHANGE_ID,
      SWEEP_POSTING_REFERENCE, PostingOutcome.REFUSED));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    workflow().depositPosted(new PostingSignal(secondAttempt, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_FILLED);
    workflow().depositPosted(new PostingSignal(orderPosting, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("sweep-posting-refused-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordADepositPostingRefusedThenRetried() throws IOException {
    // given
    var secondAttempt = POSTING_REFERENCE + ":2";
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_POSTING_FAILED)).willReturn(Recovery.retried(
      new ResultWait(secondAttempt, POSTING_TIMEOUT), 0));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.REFUSED));
    await().atMost(PATIENCE).untilAsserted(() -> then(recovery).shouldHaveNoInteractions());
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    workflow().depositPosted(new PostingSignal(secondAttempt, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(screening).should().requestScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("deposit-posting-refused-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordASweepFailedThenRefunded() throws IOException {
    // given
    var refund = refundReference(EXCHANGE_ID);
    var refundPostingReference = refundPostingReference(EXCHANGE_ID);
    var sweepFailed = new TransferSignal(SWEEP_REFERENCE, TransferOutcome.FAILED, null, null, null);
    var refunded = new TransferSignal(refund, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.SWEEP_FAILED)).willReturn(Recovery.refunding());
    given(refunds.requestRefund(EXCHANGE_ID, RefundReason.EXCHANGE_FAILED)).willReturn(new ResultWait(refund,
      Duration.ofHours(2)));
    given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(refundPostingReference,
      POSTING_TIMEOUT));
    given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> Instant.ofEpochMilli(
      environment.currentTimeMillis()).plus(Duration.ofDays(7)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(sweepFailed);
    await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().applySweep(EXCHANGE_ID, sweepFailed));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    workflow().transferSettled(refunded);
    workflow().depositPosted(new PostingSignal(refundPostingReference, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("sweep-failed-then-refunded.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAScreeningTimedOutThenRetried() throws IOException {
    // given
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.DEPOSIT_SCREENING_FAILED)).willReturn(Recovery.retried(
      new ResultWait(SCREENING_REFERENCE, Duration.ofMinutes(30)), 0));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(screening).should().requestScreening(EXCHANGE_ID));
    environment.sleep(Duration.ofMinutes(31));
    await().atMost(PATIENCE).untilAsserted(() -> then(screening).should().screeningTimedOut(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE).untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID,
      Exchange.Stage.DEPOSIT_SCREENING_FAILED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.HOLD));
    await().atMost(PATIENCE).untilAsserted(() -> then(screening).should().applyScreening(EXCHANGE_ID,
      ScreeningDecision.HOLD));
    awaitTheWorkflowAtRest();

    // when
    var history = write("screening-timed-out-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordARefundFailedThenRetriedAndItsPostingRefused() throws IOException {
    // given
    var refund = refundReference(EXCHANGE_ID);
    var secondAttempt = refund + ":2";
    var refundPostingReference = refundPostingReference(EXCHANGE_ID);
    var notRefunded = new TransferSignal(refund, TransferOutcome.FAILED, null, null, null);
    var refunded = new TransferSignal(secondAttempt, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
    given(refunds.requestRefund(EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS)).willReturn(new ResultWait(refund,
      Duration.ofHours(2)));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_FAILED)).willReturn(Recovery.retried(
      new ResultWait(secondAttempt, Duration.ofHours(2)), 0));
    given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(refundPostingReference,
      POSTING_TIMEOUT));
    given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(Duration.ofDays(7)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(notRefunded);
    await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, notRefunded));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    workflow().transferSettled(refunded);
    workflow().depositPosted(new PostingSignal(refundPostingReference, PostingOutcome.REFUSED));
    await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("refund-failed-then-retried-and-posting-refused.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordARefundScreenedThenSent() throws IOException {
    // given
    var screeningReference = refundScreeningReference(EXCHANGE_ID, 1);
    var refund = refundReference(EXCHANGE_ID);
    var refundPostingReference = refundPostingReference(EXCHANGE_ID);
    var refunded = new TransferSignal(refund, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
    given(refundScreening.requestRefundScreening(EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS)).willReturn(
      RefundScreeningStart.screening(new ResultWait(screeningReference, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, screeningReference, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(refund, Duration.ofHours(2))));
    given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(refundPostingReference,
      POSTING_TIMEOUT));
    given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(Duration.ofDays(7)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().requestRefundScreening(EXCHANGE_ID,
      RefundReason.AMOUNT_OUTSIDE_LIMITS));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(screeningReference, ScreeningDecision.PROCEED));
    workflow().transferSettled(refunded);
    workflow().depositPosted(new PostingSignal(refundPostingReference, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("refund-screened-then-sent.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordARefundScreeningRefusedThenAnOperatorsAddressSent() throws IOException {
    // given
    var firstScreening = refundScreeningReference(EXCHANGE_ID, 1);
    var secondScreening = refundScreeningReference(EXCHANGE_ID, 2);
    var refund = refundReference(EXCHANGE_ID);
    var refundPostingReference = refundPostingReference(EXCHANGE_ID);
    var refunded = new TransferSignal(refund, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
    given(refundScreening.requestRefundScreening(EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS)).willReturn(
      RefundScreeningStart.screening(new ResultWait(firstScreening, Duration.ofMinutes(30))),
      RefundScreeningStart.screening(new ResultWait(secondScreening, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, firstScreening, ScreeningDecision.REFUSE))
      .willReturn(RefundScreeningEnd.stopped());
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, secondScreening, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(refund, Duration.ofHours(2))));
    given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(refundPostingReference,
      POSTING_TIMEOUT));
    given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(Duration.ofDays(7)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().requestRefundScreening(EXCHANGE_ID,
      RefundReason.AMOUNT_OUTSIDE_LIMITS));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(firstScreening, ScreeningDecision.REFUSE));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
      firstScreening, ScreeningDecision.REFUSE));
    awaitTheWorkflowAtRest();
    workflow().refundAddressGiven();
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should(times(2)).requestRefundScreening(
      EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(secondScreening, ScreeningDecision.PROCEED));
    workflow().transferSettled(refunded);
    workflow().depositPosted(new PostingSignal(refundPostingReference, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("refund-screening-refused-then-operators-address-sent.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordARefundScreeningTimedOutThenRetried() throws IOException {
    // given
    var firstScreening = refundScreeningReference(EXCHANGE_ID, 1);
    var secondScreening = refundScreeningReference(EXCHANGE_ID, 2);
    var refund = refundReference(EXCHANGE_ID);
    var refundPostingReference = refundPostingReference(EXCHANGE_ID);
    var refunded = new TransferSignal(refund, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
    given(refundScreening.requestRefundScreening(EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS)).willReturn(
      RefundScreeningStart.screening(new ResultWait(firstScreening, Duration.ofMinutes(30))));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_SCREENING_FAILED)).willReturn(Recovery.retried(
      new ResultWait(secondScreening, Duration.ofMinutes(30)), 0));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, secondScreening, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(refund, Duration.ofHours(2))));
    given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(refundPostingReference,
      POSTING_TIMEOUT));
    given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(Duration.ofDays(7)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().requestRefundScreening(EXCHANGE_ID,
      RefundReason.AMOUNT_OUTSIDE_LIMITS));
    environment.sleep(Duration.ofMinutes(31));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().refundScreeningTimedOut(EXCHANGE_ID,
      firstScreening));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE).untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID,
      Exchange.Stage.REFUND_SCREENING_FAILED));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(secondScreening, ScreeningDecision.PROCEED));
    workflow().transferSettled(refunded);
    workflow().depositPosted(new PostingSignal(refundPostingReference, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("refund-screening-timed-out-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAScreenedRefundFailedThenScreenedAgainAndSent() throws IOException {
    // given
    var firstScreening = refundScreeningReference(EXCHANGE_ID, 1);
    var secondScreening = refundScreeningReference(EXCHANGE_ID, 2);
    var refund = refundReference(EXCHANGE_ID);
    var secondAttempt = refund + ":2";
    var refundPostingReference = refundPostingReference(EXCHANGE_ID);
    var notRefunded = new TransferSignal(refund, TransferOutcome.FAILED, null, null, null);
    var refunded = new TransferSignal(secondAttempt, TransferOutcome.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE.value(), SOME_REFUND_NETWORK_FEE.asset());
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
    given(refundScreening.requestRefundScreening(EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS)).willReturn(
      RefundScreeningStart.screening(new ResultWait(firstScreening, Duration.ofMinutes(30))),
      RefundScreeningStart.screening(new ResultWait(secondScreening, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, firstScreening, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(refund, Duration.ofHours(2))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, secondScreening, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(secondAttempt, Duration.ofHours(2))));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.REFUND_FAILED)).willReturn(Recovery.restarted());
    given(refundPosting.requestRefundPosting(EXCHANGE_ID)).willReturn(new ResultWait(refundPostingReference,
      POSTING_TIMEOUT));
    given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(Duration.ofDays(7)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().requestRefundScreening(EXCHANGE_ID,
      RefundReason.AMOUNT_OUTSIDE_LIMITS));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(firstScreening, ScreeningDecision.PROCEED));
    workflow().transferSettled(notRefunded);
    await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().applyRefund(EXCHANGE_ID, notRefunded));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should(times(2)).requestRefundScreening(
      EXCHANGE_ID, RefundReason.AMOUNT_OUTSIDE_LIMITS));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(secondScreening, ScreeningDecision.PROCEED));
    workflow().transferSettled(refunded);
    workflow().depositPosted(new PostingSignal(refundPostingReference, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("screened-refund-failed-then-screened-again.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAHoldingMoveFailedThenRetried() throws IOException {
    // given
    var move = holdingMoveReference(EXCHANGE_ID);
    var secondMove = move + ":2";
    var notMoved = new TransferSignal(move, TransferOutcome.FAILED, null, null, null);
    var moved = new TransferSignal(secondMove, TransferOutcome.COMPLETED, SOME_HOLDING_MOVE_HASH,
      SOME_HOLDING_MOVE_NETWORK_FEE.value(), SOME_HOLDING_MOVE_NETWORK_FEE.asset());
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
    given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willAnswer(invocation -> now().plus(HOLDING_MOVE_DELAY));
    given(holding.requestMove(EXCHANGE_ID)).willReturn(HoldingMoveStart.requested(new ResultWait(move,
      Duration.ofHours(2))));
    given(holding.applyMove(EXCHANGE_ID, moved)).willReturn(true);
    given(holdingPosting.requestHoldingPosting(EXCHANGE_ID)).willReturn(new ResultWait(
      holdingPostingReference(EXCHANGE_ID), POSTING_TIMEOUT));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.HOLDING_MOVE_FAILED)).willReturn(Recovery.retried(
      new ResultWait(secondMove, Duration.ofHours(2)), 0));
    given(cooldown.startCooldown(EXCHANGE_ID)).willAnswer(invocation -> now().plus(Duration.ofDays(7)));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
    environment.sleep(HOLDING_MOVE_DELAY.plusSeconds(1));
    await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().requestMove(EXCHANGE_ID));
    workflow().transferSettled(notMoved);
    await().atMost(PATIENCE).untilAsserted(() -> then(holding).should().applyMove(EXCHANGE_ID, notMoved));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    workflow().transferSettled(moved);
    workflow().depositPosted(new PostingSignal(holdingPostingReference(EXCHANGE_ID), PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(cooldown).should().startCooldown(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("holding-move-failed-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAReportAfterTheConfirmation() throws IOException {
    // given
    var later = new DepositSignal("0b2e1c4d6f8a4e39b7d0c1e2f3a4b5c6", "0xlater", new BigDecimal("1.25"), Asset.ETH, 0);
    given(activities.recordLaterDeposit(EXCHANGE_ID, later)).willReturn(new LaterDeposit(false));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    await().atMost(PATIENCE).untilAsserted(() -> then(activities).should().recordDeposit(EXCHANGE_ID,
      depositSignal(2)));
    workflow().depositSeen(later);
    await().atMost(PATIENCE).untilAsserted(() -> then(activities).should().recordLaterDeposit(EXCHANGE_ID, later));
    awaitTheWorkflowAtRest();

    // when
    var history = write("report-after-confirmation.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAFailedPayoutRetried() throws IOException {
    // given
    var payout = payoutReference(EXCHANGE_ID);
    var notPaidOut = new PayoutSignal(payout, PayoutOutcome.FAILED, Asset.ETH, new BigDecimal("15.1"), null, null,
      null, "INSUFFICIENT_BALANCE");
    var orderPosting = venueOrderPostingReference(EXCHANGE_ID, 1);
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_FILLED)).willReturn(ConversionStep.POST_THEN_END);
    given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 1)).willReturn(new ResultWait(orderPosting,
      POSTING_TIMEOUT));
    given(payouts.requestPayout(EXCHANGE_ID)).willReturn(new ResultWait(payout, Duration.ofHours(2)));
    given(payouts.applyPayout(EXCHANGE_ID, notPaidOut)).willReturn(PayoutOutcome.FAILED);
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(Recovery.retried(
      new ResultWait(payout + ":2", Duration.ofHours(2)), 0));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_FILLED);
    workflow().depositPosted(new PostingSignal(orderPosting, PostingOutcome.POSTED));
    workflow().payoutSettled(notPaidOut);
    await().atMost(PATIENCE).untilAsserted(() -> then(payouts).should().applyPayout(EXCHANGE_ID, notPaidOut));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE).untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID,
      Exchange.Stage.PAYOUT_FAILED));
    awaitTheWorkflowAtRest();

    // when
    var history = write("payout-failed-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAFailedOrderReturnedFromTheVenue() throws IOException {
    // given
    var returnReference = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
    var returnPosting = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
    var returned = new PayoutSignal(returnReference, PayoutOutcome.COMPLETED, Asset.BTC, new BigDecimal("0.5"),
      "b6ae22b3aa844210a7041aee7589627c", SOME_SWEEP_HASH, new BigDecimal("0.00002"), null);
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_REFUSED)).willReturn(ConversionStep.STOP);
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.returning());
    given(returns.requestVenueReturn(EXCHANGE_ID)).willReturn(new ResultWait(returnReference, Duration.ofHours(2)));
    given(returns.applyVenueReturn(EXCHANGE_ID, returned)).willReturn(PayoutOutcome.COMPLETED);
    given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(returnPosting,
      POSTING_TIMEOUT));
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_REFUSED);
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, ORDER_REFUSED));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    workflow().payoutSettled(returned);
    workflow().depositPosted(new PostingSignal(returnPosting, PostingOutcome.POSTED));
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("returned-from-venue.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAReturnScreenedThenSent() throws IOException {
    // given
    var screeningReference = refundScreeningReference(EXCHANGE_ID, 1);
    var returnReference = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
    var returnPosting = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
    var returned = new PayoutSignal(returnReference, PayoutOutcome.COMPLETED, Asset.BTC, new BigDecimal("0.5"),
      "b6ae22b3aa844210a7041aee7589627c", SOME_SWEEP_HASH, new BigDecimal("0.00002"), null);
    orderTheReturnOnAFailedOrder();
    given(refundScreening.requestVenueReturnScreening(EXCHANGE_ID)).willReturn(RefundScreeningStart.screening(
      new ResultWait(screeningReference, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, screeningReference, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(returnReference, Duration.ofHours(2))));
    given(returns.applyVenueReturn(EXCHANGE_ID, returned)).willReturn(PayoutOutcome.COMPLETED);
    given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(returnPosting,
      POSTING_TIMEOUT));
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAFailedOrder();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(screeningReference, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
      screeningReference, ScreeningDecision.PROCEED));
    awaitTheWorkflowAtRest();
    workflow().payoutSettled(returned);
    workflow().depositPosted(new PostingSignal(returnPosting, PostingOutcome.POSTED));
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("return-screened-then-sent.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAReturnScreeningRefused() throws IOException {
    // given
    var screeningReference = refundScreeningReference(EXCHANGE_ID, 1);
    orderTheReturnOnAFailedOrder();
    given(refundScreening.requestVenueReturnScreening(EXCHANGE_ID)).willReturn(RefundScreeningStart.screening(
      new ResultWait(screeningReference, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, screeningReference, ScreeningDecision.REFUSE))
      .willReturn(RefundScreeningEnd.stopped());
    start();
    reachAFailedOrder();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(screeningReference, ScreeningDecision.REFUSE));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
      screeningReference, ScreeningDecision.REFUSE));
    awaitTheWorkflowAtRest();

    // when
    var history = write("return-screening-refused.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAScreenedReturnFailedThenScreenedAgainAndSent() throws IOException {
    // given
    var firstScreening = refundScreeningReference(EXCHANGE_ID, 1);
    var secondScreening = refundScreeningReference(EXCHANGE_ID, 2);
    var returnReference = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
    var secondAttempt = returnReference + ":2";
    var returnPosting = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
    var notReturned = new PayoutSignal(returnReference, PayoutOutcome.FAILED, Asset.BTC, new BigDecimal("0.5"), null,
      null, null, "refused");
    var returned = new PayoutSignal(secondAttempt, PayoutOutcome.COMPLETED, Asset.BTC, new BigDecimal("0.5"),
      "b6ae22b3aa844210a7041aee7589627c", SOME_SWEEP_HASH, new BigDecimal("0.00002"), null);
    orderTheReturnOnAFailedOrder();
    given(refundScreening.requestVenueReturnScreening(EXCHANGE_ID)).willReturn(
      RefundScreeningStart.screening(new ResultWait(firstScreening, Duration.ofMinutes(30))),
      RefundScreeningStart.screening(new ResultWait(secondScreening, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, firstScreening, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(returnReference, Duration.ofHours(2))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, secondScreening, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(secondAttempt, Duration.ofHours(2))));
    given(returns.applyVenueReturn(EXCHANGE_ID, notReturned)).willReturn(PayoutOutcome.FAILED);
    given(returns.applyVenueReturn(EXCHANGE_ID, returned)).willReturn(PayoutOutcome.COMPLETED);
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_FAILED)).willReturn(Recovery.restarted());
    given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(returnPosting,
      POSTING_TIMEOUT));
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAFailedOrder();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(firstScreening, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
      firstScreening, ScreeningDecision.PROCEED));
    awaitTheWorkflowAtRest();
    workflow().payoutSettled(notReturned);
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().applyVenueReturn(EXCHANGE_ID, notReturned));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(refundScreening).should(times(2)).requestVenueReturnScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(secondScreening, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
      secondScreening, ScreeningDecision.PROCEED));
    awaitTheWorkflowAtRest();
    workflow().payoutSettled(returned);
    workflow().depositPosted(new PostingSignal(returnPosting, PostingOutcome.POSTED));
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("screened-return-failed-then-screened-again.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAReturnScreeningRefusedThenAnOperatorsAddressSent() throws IOException {
    // given
    var firstScreening = refundScreeningReference(EXCHANGE_ID, 1);
    var secondScreening = refundScreeningReference(EXCHANGE_ID, 2);
    var returnReference = EXCHANGE_ID + ":VENUE_RETURN_TRIGGERED";
    var returnPosting = EXCHANGE_ID + ":VENUE_RETURN_POSTING_TRIGGERED";
    var returned = new PayoutSignal(returnReference, PayoutOutcome.COMPLETED, Asset.BTC, new BigDecimal("0.5"),
      "b6ae22b3aa844210a7041aee7589627c", SOME_SWEEP_HASH, new BigDecimal("0.00002"), null);
    orderTheReturnOnAFailedOrder();
    given(refundScreening.requestVenueReturnScreening(EXCHANGE_ID)).willReturn(
      RefundScreeningStart.screening(new ResultWait(firstScreening, Duration.ofMinutes(30))),
      RefundScreeningStart.screening(new ResultWait(secondScreening, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, firstScreening, ScreeningDecision.REFUSE))
      .willReturn(RefundScreeningEnd.stopped());
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, secondScreening, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(returnReference, Duration.ofHours(2))));
    given(returns.applyVenueReturn(EXCHANGE_ID, returned)).willReturn(PayoutOutcome.COMPLETED);
    given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(returnPosting,
      POSTING_TIMEOUT));
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAFailedOrder();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(firstScreening, ScreeningDecision.REFUSE));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
      firstScreening, ScreeningDecision.REFUSE));
    awaitTheWorkflowAtRest();
    workflow().refundAddressGiven();
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(refundScreening).should(times(2)).requestVenueReturnScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(secondScreening, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refundScreening).should().applyRefundScreening(EXCHANGE_ID,
      secondScreening, ScreeningDecision.PROCEED));
    awaitTheWorkflowAtRest();
    workflow().payoutSettled(returned);
    workflow().depositPosted(new PostingSignal(returnPosting, PostingOutcome.POSTED));
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("return-screening-refused-then-operators-address-sent.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  private void orderTheReturnOnAFailedOrder() {
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_REFUSED)).willReturn(ConversionStep.STOP);
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.returning());
  }

  private void reachAFailedOrder() {
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_REFUSED);
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, ORDER_REFUSED));
    awaitTheWorkflowAtRest();
  }

  @Test
  void shouldRecordAConvertedDepositReturnedOnceItsAddressIsGivenWithItsShortfallWrittenOff() throws IOException {
    // given
    var shortfall = EXCHANGE_ID + ":VENUE_RETURN_SHORTFALL";
    orderTheReturnOnAFailedPayout();
    given(returns.requestSellBack(EXCHANGE_ID)).willReturn(null, new ResultWait(SELL_BACK_REFERENCE,
      Duration.ofMinutes(30)));
    given(returns.applySellBack(EXCHANGE_ID, SOLD_BACK)).willReturn(ConversionStep.POST_THEN_END);
    given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_POSTING_REFERENCE,
      POSTING_TIMEOUT));
    given(returns.applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING_REFERENCE, PostingOutcome.POSTED))
      .willReturn(SellBackPostingEnd.SOLD_BACK);
    given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.shortfall(shortfall));
    screenAndSendTheConvertedReturn();
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAFailedPayout();
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().requestSellBack(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().refundAddressGiven();
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(SOLD_BACK);
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(SELL_BACK_POSTING_REFERENCE, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().settleSellBack(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().shortfallSettled(new ShortfallSignal(shortfall, true));
    sendTheConvertedReturn();
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("converted-return-address-given-then-shortfall-written-off.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAConvertedDepositsSellBackRejectedThenPartFilledThenSoldBack() throws IOException {
    // given
    var thirdSellBack = venueOrderReference(EXCHANGE_ID, 3);
    var thirdSellBackPosting = venueOrderPostingReference(EXCHANGE_ID, 3);
    var fourthSellBack = venueOrderReference(EXCHANGE_ID, 4);
    var fourthSellBackPosting = venueOrderPostingReference(EXCHANGE_ID, 4);
    var rejected = new VenueOrderSignal(SELL_BACK_REFERENCE, VenueOrderOutcome.FAILED, null, null, null, null, null,
      null, null, null, "refused");
    var partFilled = new VenueOrderSignal(thirdSellBack, VenueOrderOutcome.COMPLETED, "12569099456", Asset.ETH,
      new BigDecimal("5"), new BigDecimal("3.1152766"), new BigDecimal("3.1152766"), Asset.BTC,
      new BigDecimal("0.3"), new BigDecimal("0.0003"), null);
    var remainderFilled = new VenueOrderSignal(fourthSellBack, VenueOrderOutcome.COMPLETED, "12569099457",
      Asset.ETH, new BigDecimal("3.1152766"), new BigDecimal("0"), new BigDecimal("0"), Asset.BTC,
      new BigDecimal("0.2"), new BigDecimal("0.0002"), null);
    orderTheReturnOnAFailedPayout();
    given(returns.requestSellBack(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_REFERENCE,
      Duration.ofMinutes(30)));
    given(returns.applySellBack(EXCHANGE_ID, rejected)).willReturn(ConversionStep.STOP);
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_FAILED)).willReturn(
      Recovery.retried(new ResultWait(thirdSellBack, Duration.ofMinutes(30)), 0),
      Recovery.retried(new ResultWait(fourthSellBack, Duration.ofMinutes(30)), 0));
    given(returns.applySellBack(EXCHANGE_ID, partFilled)).willReturn(ConversionStep.POST_THEN_REPRICE);
    given(returns.applySellBack(EXCHANGE_ID, remainderFilled)).willReturn(ConversionStep.POST_THEN_END);
    given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(thirdSellBackPosting,
      POSTING_TIMEOUT), new ResultWait(fourthSellBackPosting, POSTING_TIMEOUT));
    given(returns.applySellBackPosting(EXCHANGE_ID, thirdSellBackPosting, PostingOutcome.POSTED))
      .willReturn(SellBackPostingEnd.REMAINDER_LEFT);
    given(returns.applySellBackPosting(EXCHANGE_ID, fourthSellBackPosting, PostingOutcome.POSTED))
      .willReturn(SellBackPostingEnd.SOLD_BACK);
    given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.none());
    screenAndSendTheConvertedReturn();
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAFailedPayout();
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(rejected);
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().applySellBack(EXCHANGE_ID, rejected));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(partFilled);
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(thirdSellBackPosting, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().applySellBackPosting(EXCHANGE_ID,
      thirdSellBackPosting, PostingOutcome.POSTED));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(remainderFilled);
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(fourthSellBackPosting, PostingOutcome.POSTED));
    sendTheConvertedReturn();
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("converted-return-sell-back-rejected-then-part-filled.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAConvertedDepositsShortfallRejectedThenWrittenOffOnARetry() throws IOException {
    // given
    var shortfall = EXCHANGE_ID + ":VENUE_RETURN_SHORTFALL";
    var secondShortfall = shortfall + ":2";
    orderTheReturnOnAFailedPayout();
    given(returns.requestSellBack(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_REFERENCE,
      Duration.ofMinutes(30)));
    given(returns.applySellBack(EXCHANGE_ID, SOLD_BACK)).willReturn(ConversionStep.POST_THEN_END);
    given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_POSTING_REFERENCE,
      POSTING_TIMEOUT));
    given(returns.applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING_REFERENCE, PostingOutcome.POSTED))
      .willReturn(SellBackPostingEnd.SOLD_BACK);
    given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.shortfall(shortfall));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_RETURN_SHORTFALL_FAILED)).willReturn(
      Recovery.retried(new ResultWait(secondShortfall, Duration.ZERO), 0));
    screenAndSendTheConvertedReturn();
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAFailedPayout();
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(SOLD_BACK);
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(SELL_BACK_POSTING_REFERENCE, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().settleSellBack(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().shortfallSettled(new ShortfallSignal(shortfall, false));
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().applyShortfall(EXCHANGE_ID, shortfall,
      false));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    awaitTheWorkflowAtRest();
    workflow().shortfallSettled(new ShortfallSignal(secondShortfall, true));
    sendTheConvertedReturn();
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("converted-return-shortfall-rejected-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAConvertedDepositWithNothingPaidOutSoldBackAfterATimeoutWithItsSurplusPosted() throws IOException {
    // given
    var surplus = EXCHANGE_ID + ":VENUE_RETURN_SURPLUS_POSTING_TRIGGERED";
    var surplusSellBack = new VenueOrderSignal(SELL_BACK_REFERENCE, VenueOrderOutcome.COMPLETED, "12569099455",
      Asset.ETH, new BigDecimal("8.1152766"), new BigDecimal("0"), new BigDecimal("0"), Asset.BTC,
      new BigDecimal("0.51"), new BigDecimal("0.0005"), null);
    var orderPosting = venueOrderPostingReference(EXCHANGE_ID, 1);
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_FILLED)).willReturn(ConversionStep.POST_THEN_END);
    given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 1)).willReturn(new ResultWait(orderPosting,
      POSTING_TIMEOUT));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(Recovery.returning());
    given(returns.requestSellBack(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_REFERENCE,
      Duration.ofMinutes(30)));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_SELL_BACK_FAILED)).willReturn(Recovery.retried(
      new ResultWait(SELL_BACK_REFERENCE, Duration.ofMinutes(30)), 0));
    given(returns.applySellBack(EXCHANGE_ID, surplusSellBack)).willReturn(ConversionStep.POST_THEN_END);
    given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(SELL_BACK_POSTING_REFERENCE,
      POSTING_TIMEOUT));
    given(returns.applySellBackPosting(EXCHANGE_ID, SELL_BACK_POSTING_REFERENCE, PostingOutcome.POSTED))
      .willReturn(SellBackPostingEnd.SOLD_BACK);
    given(returns.settleSellBack(EXCHANGE_ID)).willReturn(SellBackSettlement.surplus(new ResultWait(surplus,
      POSTING_TIMEOUT)));
    screenAndSendTheConvertedReturn();
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_FILLED);
    workflow().depositPosted(new PostingSignal(orderPosting, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(payouts).should().requestPayout(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().requestSellBack(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    environment.sleep(Duration.ofMinutes(31));
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().sellBackTimedOut(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    await().atMost(PATIENCE).untilAsserted(() -> then(recovery).should().carryOut(EXCHANGE_ID,
      Exchange.Stage.VENUE_SELL_BACK_FAILED));
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(surplusSellBack);
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().requestSellBackPosting(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(SELL_BACK_POSTING_REFERENCE, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().settleSellBack(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(surplus, PostingOutcome.POSTED));
    sendTheConvertedReturn();
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("converted-return-nothing-paid-out-sell-back-timed-out-then-surplus-posted.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAPartConvertedDepositReturnedAfterARejectedOrderWithItsShortfallWrittenOff() throws IOException {
    // given
    var secondOrder = venueOrderReference(EXCHANGE_ID, 2);
    var sellBack = venueOrderReference(EXCHANGE_ID, 3);
    var sellBackPosting = venueOrderPostingReference(EXCHANGE_ID, 3);
    var shortfall = EXCHANGE_ID + ":VENUE_RETURN_SHORTFALL";
    var secondRefused = new VenueOrderSignal(secondOrder, VenueOrderOutcome.FAILED, null, null, null, null, null,
      null, null, null, "refused");
    var soldBack = new VenueOrderSignal(sellBack, VenueOrderOutcome.COMPLETED, "12569099456", Asset.ETH,
      new BigDecimal("4.7952"), new BigDecimal("0"), new BigDecimal("0"), Asset.BTC, new BigDecimal("0.29"),
      new BigDecimal("0.00029"), null);
    sellPartOfTheDeposit();
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 2)).willReturn(new ResultWait(secondOrder,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 2, secondRefused)).willReturn(ConversionStep.STOP);
    sellBackOnceOrdered(sellBack, soldBack, sellBackPosting, SellBackSettlement.shortfall(shortfall));
    screenAndSendTheConvertedReturn();
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAPartConversion();
    workflow().venueOrderSettled(secondRefused);
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 2, secondRefused));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(soldBack);
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(sellBackPosting, PostingOutcome.POSTED));
    await().atMost(PATIENCE).untilAsserted(() -> then(returns).should().settleSellBack(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().shortfallSettled(new ShortfallSignal(shortfall, true));
    sendTheConvertedReturn();
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("part-converted-return-after-rejected-order-shortfall-written-off.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAPartConvertedDepositReturnedAtTheCap() throws IOException {
    // given
    var sellBack = venueOrderReference(EXCHANGE_ID, 2);
    var sellBackPosting = venueOrderPostingReference(EXCHANGE_ID, 2);
    var soldBack = new VenueOrderSignal(sellBack, VenueOrderOutcome.COMPLETED, "12569099456", Asset.ETH,
      new BigDecimal("4.7952"), new BigDecimal("0"), new BigDecimal("0"), Asset.BTC, new BigDecimal("0.31"),
      new BigDecimal("0.00031"), null);
    sellPartOfTheDeposit();
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 2)).willReturn(null);
    sellBackOnceOrdered(sellBack, soldBack, sellBackPosting, SellBackSettlement.none());
    screenAndSendTheConvertedReturn();
    start();
    given(cooldown.startCooldown(EXCHANGE_ID)).willReturn(now());
    reachAPartConversion();
    await().atMost(PATIENCE).untilAsserted(() -> then(venueOrders).should().requestVenueOrder(EXCHANGE_ID, 2));
    awaitTheWorkflowAtRest();
    workflow().recoveryOrdered();
    awaitTheWorkflowAtRest();
    workflow().venueOrderSettled(soldBack);
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(sellBackPosting, PostingOutcome.POSTED));
    sendTheConvertedReturn();
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

    // when
    var history = write("part-converted-return-at-the-cap.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  private static final VenueOrderSignal ORDER_PART_FILLED = new VenueOrderSignal(VENUE_ORDER_REFERENCE,
    VenueOrderOutcome.COMPLETED, "12569099453", Asset.BTC, new BigDecimal("0.3"), new BigDecimal("0.2"),
    new BigDecimal("0.19"), Asset.ETH, new BigDecimal("4.8"), new BigDecimal("0.0048"), null);

  private void sellPartOfTheDeposit() {
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_PART_FILLED)).willReturn(
      ConversionStep.POST_THEN_REPRICE);
    given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 1)).willReturn(new ResultWait(
      venueOrderPostingReference(EXCHANGE_ID, 1), POSTING_TIMEOUT));
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.VENUE_ORDER_FAILED)).willReturn(Recovery.sellingBack());
  }

  private void sellBackOnceOrdered(String sellBack, VenueOrderSignal soldBack, String sellBackPosting,
    SellBackSettlement settlement) {
    given(returns.requestSellBack(EXCHANGE_ID)).willReturn(new ResultWait(sellBack, Duration.ofMinutes(30)));
    given(returns.applySellBack(EXCHANGE_ID, soldBack)).willReturn(ConversionStep.POST_THEN_END);
    given(returns.requestSellBackPosting(EXCHANGE_ID)).willReturn(new ResultWait(sellBackPosting, POSTING_TIMEOUT));
    given(returns.applySellBackPosting(EXCHANGE_ID, sellBackPosting, PostingOutcome.POSTED))
      .willReturn(SellBackPostingEnd.SOLD_BACK);
    given(returns.settleSellBack(EXCHANGE_ID)).willReturn(settlement);
  }

  private void reachAPartConversion() {
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_PART_FILLED);
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, ORDER_PART_FILLED));
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(venueOrderPostingReference(EXCHANGE_ID, 1), PostingOutcome.POSTED));
    awaitTheWorkflowAtRest();
  }

  private void orderTheReturnOnAFailedPayout() {
    var orderPosting = venueOrderPostingReference(EXCHANGE_ID, 1);
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_FILLED)).willReturn(ConversionStep.POST_THEN_END);
    given(venueOrderPosting.requestVenueOrderPosting(EXCHANGE_ID, 1)).willReturn(new ResultWait(orderPosting,
      POSTING_TIMEOUT));
    given(payouts.requestPayout(EXCHANGE_ID)).willReturn(new ResultWait(payoutReference(EXCHANGE_ID),
      Duration.ofHours(2)));
    given(payouts.applyPayout(EXCHANGE_ID, NOT_PAID_OUT)).willReturn(PayoutOutcome.FAILED);
    given(recovery.carryOut(EXCHANGE_ID, Exchange.Stage.PAYOUT_FAILED)).willReturn(Recovery.returning());
  }

  private void reachAFailedPayout() {
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_FILLED);
    workflow().depositPosted(new PostingSignal(venueOrderPostingReference(EXCHANGE_ID, 1), PostingOutcome.POSTED));
    workflow().payoutSettled(NOT_PAID_OUT);
    await().atMost(PATIENCE).untilAsserted(() -> then(payouts).should().applyPayout(EXCHANGE_ID, NOT_PAID_OUT));
    awaitTheWorkflowAtRest();
  }

  private void screenAndSendTheConvertedReturn() {
    var screeningReference = refundScreeningReference(EXCHANGE_ID, 1);
    given(refundScreening.requestVenueReturnScreening(EXCHANGE_ID)).willReturn(RefundScreeningStart.screening(
      new ResultWait(screeningReference, Duration.ofMinutes(30))));
    given(refundScreening.applyRefundScreening(EXCHANGE_ID, screeningReference, ScreeningDecision.PROCEED))
      .willReturn(RefundScreeningEnd.refundRequested(new ResultWait(RETURN_REFERENCE, Duration.ofHours(2))));
    given(returns.applyVenueReturn(EXCHANGE_ID, RETURNED)).willReturn(PayoutOutcome.COMPLETED);
    given(returns.requestVenueReturnPosting(EXCHANGE_ID)).willReturn(new ResultWait(RETURN_POSTING_REFERENCE,
      POSTING_TIMEOUT));
  }

  private void sendTheConvertedReturn() {
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(refundScreening).should().requestVenueReturnScreening(EXCHANGE_ID));
    awaitTheWorkflowAtRest();
    workflow().addressScreened(new AddressScreeningSignal(refundScreeningReference(EXCHANGE_ID, 1),
      ScreeningDecision.PROCEED));
    awaitTheWorkflowAtRest();
    workflow().payoutSettled(RETURNED);
    awaitTheWorkflowAtRest();
    workflow().depositPosted(new PostingSignal(RETURN_POSTING_REFERENCE, PostingOutcome.POSTED));
  }

  @Test
  void shouldRecordAnExchangeConvertedThenStopped() throws IOException {
    // given
    given(venueOrders.requestVenueOrder(EXCHANGE_ID, 1)).willReturn(new ResultWait(VENUE_ORDER_REFERENCE,
      Duration.ofMinutes(30)));
    given(venueOrders.applyVenueOrder(EXCHANGE_ID, 1, ORDER_REFUSED)).willReturn(ConversionStep.STOP);
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    workflow().transferSettled(SWEPT);
    workflow().venueCredited(new CreditSignal(CREDIT_REFERENCE));
    workflow().depositPosted(new PostingSignal(SWEEP_POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().venueOrderSettled(ORDER_REFUSED);
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(venueOrders).should().applyVenueOrder(EXCHANGE_ID, 1, ORDER_REFUSED));
    awaitTheWorkflowAtRest();

    // when
    var history = write("converted-then-stopped.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAnExchangeWaitingForARefundAddress() throws IOException {
    // given
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS));
    given(refunds.holdingMoveDueAt(EXCHANGE_ID)).willReturn(now().plus(HOLDING_MOVE_DELAY));
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(refunds).should().holdingMoveDueAt(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("waiting-for-refund-address.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAnExchangeWaitingForTheGuestsApproval() throws IOException {
    // given
    given(sweep.checkAmountReceived(EXCHANGE_ID)).willReturn(AmountCheckResult.drifted(now().plus(APPROVAL_TIMEOUT)));
    given(approvals.closeApproval(EXCHANGE_ID)).willReturn(ApprovalAnswer.APPROVED);
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    await().atMost(PATIENCE).untilAsserted(() -> then(sweep).should().checkAmountReceived(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("waiting-for-approval.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAnExchangeHeldForReview() throws IOException {
    // given
    start();
    workflow().depositSeen(MAPPER.toSignal(seenDeposit(2)));
    workflow().depositPosted(new PostingSignal(POSTING_REFERENCE, PostingOutcome.POSTED));
    workflow().depositScreened(new ScreeningSignal(SCREENING_REFERENCE, ScreeningDecision.HOLD));
    await().atMost(PATIENCE)
      .untilAsserted(() -> then(screening).should().applyScreening(EXCHANGE_ID, ScreeningDecision.HOLD));
    awaitTheWorkflowAtRest();

    // when
    var history = write("held-for-review.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAnExchangeExpiredInItsLateDepositWindow() throws IOException {
    // given
    start();
    environment.sleep(DEPOSIT_WINDOW.plusSeconds(1));
    await().atMost(PATIENCE).untilAsserted(() -> then(activities).should().expire(EXCHANGE_ID));
    awaitTheWorkflowAtRest();

    // when
    var history = write("expired-in-late-window.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  private void start() {
    var deadline = now().plus(DEPOSIT_WINDOW);
    given(activities.expire(EXCHANGE_ID)).willReturn(deadline.plus(LATE_DEPOSIT_WINDOW));
    var workflow = client.newWorkflowStub(ExchangeWorkflow.class,
      WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(EXCHANGE_ID.toString()).build());
    WorkflowClient.start(workflow::run, new ExchangeWorkflowStart(EXCHANGE_ID, deadline));
  }

  private ExchangeWorkflow workflow() {
    return client.newWorkflowStub(ExchangeWorkflow.class, EXCHANGE_ID.toString());
  }

  private void awaitTheWorkflowAtRest() {
    await().atMost(PATIENCE).until(() -> {
      var described = describe();
      return described.getPendingActivitiesCount() == 0 && !described.hasPendingWorkflowTask();
    });
  }

  private DescribeWorkflowExecutionResponse describe() {
    var request = DescribeWorkflowExecutionRequest.newBuilder()
      .setNamespace(environment.getNamespace())
      .setExecution(WorkflowExecution.newBuilder().setWorkflowId(EXCHANGE_ID.toString()))
      .build();
    return environment.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(request);
  }

  private Path write(String name) throws IOException {
    var directory = Path.of(System.getProperty(DIRECTORY));
    Files.createDirectories(directory);
    return Files.writeString(directory.resolve(name), client.fetchHistory(EXCHANGE_ID.toString()).toJson(true),
      StandardOpenOption.CREATE_NEW);
  }

  private Instant now() {
    return Instant.ofEpochMilli(environment.currentTimeMillis());
  }
}
