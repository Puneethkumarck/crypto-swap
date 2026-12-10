package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSignal;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.venueCreditReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import com.cryptoswap.exchange.domain.exchange.model.core.ConversionStep;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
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
    var sweepPosting = mock(SweepPostingActivities.class, withSettings().withoutAnnotations());
    venueOrders = mock(VenueOrderActivities.class, withSettings().withoutAnnotations());
    refunds = mock(RefundActivities.class, withSettings().withoutAnnotations());
    approvals = mock(ApprovalActivities.class, withSettings().withoutAnnotations());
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
      venueOrders, mock(VenueOrderPostingActivities.class, withSettings().withoutAnnotations()),
      mock(PayoutActivities.class, withSettings().withoutAnnotations()),
      mock(PayoutPostingActivities.class, withSettings().withoutAnnotations()), refunds,
      mock(RefundPostingActivities.class, withSettings().withoutAnnotations()),
      approvals,
      mock(CooldownActivities.class, withSettings().withoutAnnotations()),
      mock(HoldingActivities.class, withSettings().withoutAnnotations()),
      mock(HoldingPostingActivities.class, withSettings().withoutAnnotations()));
    environment.start();
    client = environment.getWorkflowClient();
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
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
    client.newUntypedWorkflowStub(EXCHANGE_ID.toString()).getResult(Void.class);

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
