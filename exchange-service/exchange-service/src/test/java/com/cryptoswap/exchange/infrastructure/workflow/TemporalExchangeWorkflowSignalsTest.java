package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.FAILED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_ORDER_FAILURE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowUnavailableException;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderOutcome;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.PayoutSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.VenueOrderSignalMapper;
import io.grpc.Status;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflow.v1.WorkflowExecutionInfo;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionResponse;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionDescription;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowServiceException;
import io.temporal.client.WorkflowStub;
import io.temporal.common.converter.DefaultDataConverter;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(MockitoExtension.class)
class TemporalExchangeWorkflowSignalsTest {

  private static final String WORKFLOW_ID = SOME_EXCHANGE_ID.toString();
  private static final DepositSignalMapper MAPPER = Mappers.getMapper(DepositSignalMapper.class);
  private static final WorkflowExecution EXECUTION = WorkflowExecution.newBuilder().setWorkflowId(WORKFLOW_ID)
    .build();
  private static final WorkflowNotFoundException NOT_FOUND = new WorkflowNotFoundException(EXECUTION,
    "ExchangeWorkflow", Status.NOT_FOUND.asRuntimeException());
  private static final WorkflowServiceException UNAVAILABLE = new WorkflowServiceException(EXECUTION,
    "ExchangeWorkflow", Status.UNAVAILABLE.asRuntimeException());

  @Mock
  private WorkflowClient client;
  @Mock
  private ExchangeWorkflow workflow;
  @Mock
  private WorkflowStub untyped;

  private TemporalExchangeWorkflowSignals signals;

  @BeforeEach
  void setUp() {
    signals = new TemporalExchangeWorkflowSignals(client, MAPPER, Mappers.getMapper(TransferSignalMapper.class),
      Mappers.getMapper(VenueOrderSignalMapper.class), Mappers.getMapper(PayoutSignalMapper.class));
    given(client.newWorkflowStub(ExchangeWorkflow.class, WORKFLOW_ID)).willReturn(workflow);
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReached() {
    // given
    willThrow(UNAVAILABLE).given(workflow).depositSeen(MAPPER.toSignal(seenDeposit(1)));

    // when / then
    assertThatThrownBy(() -> signals.depositSeen(SOME_EXCHANGE_ID, seenDeposit(1)))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedToDescribeTheWorkflow() {
    // given
    willThrow(NOT_FOUND).given(workflow).depositSeen(MAPPER.toSignal(seenDeposit(1)));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willThrow(UNAVAILABLE);

    // when / then
    assertThatThrownBy(() -> signals.depositSeen(SOME_EXCHANGE_ID, seenDeposit(1)))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @ParameterizedTest
  @EnumSource(value = WorkflowExecutionStatus.class, names = {"WORKFLOW_EXECUTION_STATUS_RUNNING",
    "WORKFLOW_EXECUTION_STATUS_CONTINUED_AS_NEW", "WORKFLOW_EXECUTION_STATUS_PAUSED",
    "WORKFLOW_EXECUTION_STATUS_UNSPECIFIED"})
  void shouldTryAgainWhenTheWorkflowIsDescribedAsNotClosed(WorkflowExecutionStatus status) {
    // given
    willThrow(NOT_FOUND).given(workflow).depositSeen(MAPPER.toSignal(seenDeposit(1)));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(status));

    // when / then
    assertThatThrownBy(() -> signals.depositSeen(SOME_EXCHANGE_ID, seenDeposit(1)))
      .isInstanceOf(ExchangeWorkflowNotStartedException.class)
      .hasMessage("The Workflow of Exchange %s has not started".formatted(SOME_EXCHANGE_ID))
      .hasCause(NOT_FOUND);
  }

  @ParameterizedTest
  @EnumSource(value = WorkflowExecutionStatus.class, names = {"WORKFLOW_EXECUTION_STATUS_COMPLETED",
    "WORKFLOW_EXECUTION_STATUS_FAILED", "WORKFLOW_EXECUTION_STATUS_CANCELED", "WORKFLOW_EXECUTION_STATUS_TERMINATED",
    "WORKFLOW_EXECUTION_STATUS_TIMED_OUT"})
  void shouldDropTheDepositOfAClosedWorkflow(WorkflowExecutionStatus status) {
    // given
    willThrow(NOT_FOUND).given(workflow).depositSeen(MAPPER.toSignal(seenDeposit(1)));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(status));

    // when / then
    assertThatCode(() -> signals.depositSeen(SOME_EXCHANGE_ID, seenDeposit(1)))
      .doesNotThrowAnyException();
  }

  @Test
  void shouldSignalTheScreeningDecisionUnderItsReference() {
    // when
    signals.depositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, ScreeningDecision.HOLD);

    // then
    then(workflow).should().depositScreened(new ScreeningSignal(SOME_SCREENING_REFERENCE, ScreeningDecision.HOLD));
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForAScreeningDecision() {
    // given
    willThrow(UNAVAILABLE).given(workflow)
      .depositScreened(new ScreeningSignal(SOME_SCREENING_REFERENCE, ScreeningDecision.PROCEED));

    // when / then
    assertThatThrownBy(
      () -> signals.depositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, ScreeningDecision.PROCEED))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldDropTheScreeningDecisionOfAClosedWorkflow() {
    // given
    willThrow(NOT_FOUND).given(workflow)
      .depositScreened(new ScreeningSignal(SOME_SCREENING_REFERENCE, ScreeningDecision.HOLD));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));

    // when / then
    assertThatCode(() -> signals.depositScreened(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, ScreeningDecision.HOLD))
      .doesNotThrowAnyException();
  }

  @Test
  void shouldSignalTheAddressScreeningDecisionUnderItsReference() {
    // when
    signals.addressScreened(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.REFUSE);

    // then
    then(workflow).should().addressScreened(new AddressScreeningSignal(SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.REFUSE));
  }

  @Test
  void shouldDropTheAddressScreeningDecisionOfAClosedWorkflow() {
    // given
    willThrow(NOT_FOUND).given(workflow)
      .addressScreened(new AddressScreeningSignal(SOME_REFUND_SCREENING_REFERENCE, ScreeningDecision.PROCEED));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));

    // when / then
    assertThatCode(() -> signals.addressScreened(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      ScreeningDecision.PROCEED)).doesNotThrowAnyException();
  }

  @Test
  void shouldSignalThePostingResultUnderItsReference() {
    // when
    signals.depositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.POSTED);

    // then
    then(workflow).should().depositPosted(new PostingSignal(SOME_POSTING_REFERENCE, PostingOutcome.POSTED));
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForAPostingResult() {
    // given
    willThrow(UNAVAILABLE).given(workflow)
      .depositPosted(new PostingSignal(SOME_POSTING_REFERENCE, PostingOutcome.REFUSED));

    // when / then
    assertThatThrownBy(() -> signals.depositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.REFUSED))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldDropThePostingResultOfAClosedWorkflow() {
    // given
    willThrow(NOT_FOUND).given(workflow)
      .depositPosted(new PostingSignal(SOME_POSTING_REFERENCE, PostingOutcome.POSTED));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));

    // when / then
    assertThatCode(() -> signals.depositPosted(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, PostingOutcome.POSTED))
      .doesNotThrowAnyException();
  }

  @Test
  void shouldSignalTheTransferResultUnderItsReferenceWithItsHashAndFee() {
    // when
    signals.transferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, COMPLETED_SWEEP);

    // then
    then(workflow).should().transferSettled(new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.COMPLETED,
      SOME_SWEEP_HASH, SOME_SWEEP_FEE.value(), SOME_SWEEP_FEE.asset()));
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForATransferResult() {
    // given
    willThrow(UNAVAILABLE).given(workflow)
      .transferSettled(new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.FAILED, null, null, null));

    // when / then
    assertThatThrownBy(() -> signals.transferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, FAILED_SWEEP))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldDropTheTransferResultOfAClosedWorkflow() {
    // given
    willThrow(NOT_FOUND).given(workflow)
      .transferSettled(new TransferSignal(SOME_SWEEP_REFERENCE, TransferOutcome.FAILED, null, null, null));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));

    // when / then
    assertThatCode(() -> signals.transferSettled(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, FAILED_SWEEP))
      .doesNotThrowAnyException();
  }

  @Test
  void shouldSignalTheVenueCreditUnderItsReference() {
    // when
    signals.venueCredited(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE);

    // then
    then(workflow).should().venueCredited(new CreditSignal(SOME_VENUE_CREDIT_REFERENCE));
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForAVenueCredit() {
    // given
    willThrow(UNAVAILABLE).given(workflow).venueCredited(new CreditSignal(SOME_VENUE_CREDIT_REFERENCE));

    // when / then
    assertThatThrownBy(() -> signals.venueCredited(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldSignalAVenueOrderResultUnderItsReferenceInPlainValues() {
    // when
    signals.venueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, PART_FILLED_ORDER);

    // then
    then(workflow).should().venueOrderSettled(new VenueOrderSignal(FIRST_ORDER_REFERENCE, VenueOrderOutcome.COMPLETED,
      SOME_BINANCE_ORDER_ID, Asset.BTC, new BigDecimal("0.3"), new BigDecimal("0.2"), new BigDecimal("0.19"),
      Asset.ETH, new BigDecimal("4.8"), new BigDecimal("0.0048"), null));
  }

  @Test
  void shouldSignalAFailedVenueOrderWithItsReason() {
    // when
    signals.venueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, FAILED_ORDER);

    // then
    then(workflow).should().venueOrderSettled(new VenueOrderSignal(FIRST_ORDER_REFERENCE, VenueOrderOutcome.FAILED,
      null, null, null, null, null, null, null, null, SOME_ORDER_FAILURE));
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForAVenueOrderResult() {
    // given
    willThrow(UNAVAILABLE).given(workflow).venueOrderSettled(new VenueOrderSignal(FIRST_ORDER_REFERENCE,
      VenueOrderOutcome.FAILED, null, null, null, null, null, null, null, null, SOME_ORDER_FAILURE));

    // when / then
    assertThatThrownBy(() -> signals.venueOrderSettled(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, FAILED_ORDER))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldSignalAPayoutResultUnderItsReferenceInPlainValues() {
    // when
    signals.payoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, COMPLETED_PAYOUT);

    // then
    then(workflow).should().payoutSettled(new PayoutSignal(SOME_PAYOUT_REFERENCE, PayoutOutcome.COMPLETED, Asset.ETH,
      new BigDecimal("8.07470021"), SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, new BigDecimal("0.0004"), null));
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForAPayoutResult() {
    // given
    willThrow(UNAVAILABLE).given(workflow).payoutSettled(new PayoutSignal(SOME_PAYOUT_REFERENCE,
      PayoutOutcome.FAILED, Asset.ETH, new BigDecimal("8.07470021"), null, null, null, SOME_PAYOUT_FAILURE));

    // when / then
    assertThatThrownBy(() -> signals.payoutSettled(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, FAILED_PAYOUT))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldSignalTheDropOfTheTransfer() {
    // when
    signals.depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

    // then
    then(workflow).should().depositDropped(new DepositDroppedSignal(SOME_TRANSFER_ID));
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForADrop() {
    // given
    willThrow(UNAVAILABLE).given(workflow).depositDropped(new DepositDroppedSignal(SOME_TRANSFER_ID));

    // when / then
    assertThatThrownBy(() -> signals.depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldDropTheDropOfAClosedWorkflow() {
    // given
    willThrow(NOT_FOUND).given(workflow).depositDropped(new DepositDroppedSignal(SOME_TRANSFER_ID));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));

    // when / then
    assertThatCode(() -> signals.depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID))
      .doesNotThrowAnyException();
  }

  @Test
  void shouldTryAgainWhenTheWorkflowOfADropHasNotStarted() {
    // given
    willThrow(NOT_FOUND).given(workflow).depositDropped(new DepositDroppedSignal(SOME_TRANSFER_ID));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willThrow(NOT_FOUND);

    // when / then
    assertThatThrownBy(() -> signals.depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID))
      .isInstanceOf(ExchangeWorkflowNotStartedException.class);
  }

  @Test
  void shouldSignalThatTheGuestAnswered() {
    // when
    signals.approvalAnswered(SOME_EXCHANGE_ID);

    // then
    then(workflow).should().approvalAnswered();
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForAnAnswer() {
    // given
    willThrow(UNAVAILABLE).given(workflow).approvalAnswered();

    // when / then
    assertThatThrownBy(() -> signals.approvalAnswered(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasCause(UNAVAILABLE);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportAnAnswerAClosedWorkflowCannotTake(CapturedOutput output) {
    // given
    willThrow(NOT_FOUND).given(workflow).approvalAnswered();
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED));

    // when
    signals.approvalAnswered(SOME_EXCHANGE_ID);

    // then
    assertThat(output.getAll()).containsPattern("ERROR .*Signal dropped: the Exchange Workflow has closed, so an "
      + "operator must act on the answer exchangeId=" + SOME_EXCHANGE_ID
      + " status=WORKFLOW_EXECUTION_STATUS_TERMINATED signal=\\[Approval answered]");
  }

  @Test
  void shouldSignalThatTheReviewIsDecided() {
    // when
    signals.reviewDecided(SOME_EXCHANGE_ID);

    // then
    then(workflow).should().reviewDecided();
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForAReviewDecision() {
    // given
    willThrow(UNAVAILABLE).given(workflow).reviewDecided();

    // when / then
    assertThatThrownBy(() -> signals.reviewDecided(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasCause(UNAVAILABLE);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportAReviewDecisionAClosedWorkflowCannotTake(CapturedOutput output) {
    // given
    willThrow(NOT_FOUND).given(workflow).reviewDecided();
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED));

    // when
    signals.reviewDecided(SOME_EXCHANGE_ID);

    // then
    assertThat(output.getAll()).containsPattern("ERROR .*Signal dropped: the Exchange Workflow has closed, so an "
      + "operator must act on the decision exchangeId=" + SOME_EXCHANGE_ID
      + " status=WORKFLOW_EXECUTION_STATUS_TERMINATED signal=\\[Review decided]");
  }

  @Test
  void shouldSignalThatTheRefundAddressWasGiven() {
    // when
    signals.refundAddressGiven(SOME_EXCHANGE_ID);

    // then
    then(workflow).should().refundAddressGiven();
  }

  @Test
  void shouldTryAgainWhenTemporalCannotBeReachedForARefundAddress() {
    // given
    willThrow(UNAVAILABLE).given(workflow).refundAddressGiven();

    // when / then
    assertThatThrownBy(() -> signals.refundAddressGiven(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeWorkflowUnavailableException.class)
      .hasMessage("The Workflow of Exchange %s could not be reached".formatted(SOME_EXCHANGE_ID))
      .hasCause(UNAVAILABLE);
  }

  @Test
  void shouldTryAgainWhenTheWorkflowOfARefundAddressHasNotStarted() {
    // given
    willThrow(NOT_FOUND).given(workflow).refundAddressGiven();
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willThrow(NOT_FOUND);

    // when / then
    assertThatThrownBy(() -> signals.refundAddressGiven(SOME_EXCHANGE_ID))
      .isInstanceOf(ExchangeWorkflowNotStartedException.class);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportARefundAddressAClosedWorkflowCannotTake(CapturedOutput output) {
    // given
    willThrow(NOT_FOUND).given(workflow).refundAddressGiven();
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED));

    // when
    signals.refundAddressGiven(SOME_EXCHANGE_ID);

    // then
    assertThat(output.getAll()).containsPattern("ERROR .*Signal dropped: the Exchange Workflow has closed, so an "
      + "operator must send the refund exchangeId=" + SOME_EXCHANGE_ID
      + " status=WORKFLOW_EXECUTION_STATUS_TERMINATED signal=\\[Refund Address given]");
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldDropOtherSignalsOfAClosedWorkflowAtInfo(CapturedOutput output) {
    // given
    willThrow(NOT_FOUND).given(workflow).depositDropped(new DepositDroppedSignal(SOME_TRANSFER_ID));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));

    // when
    signals.depositDropped(SOME_EXCHANGE_ID, SOME_TRANSFER_ID);

    // then
    assertThat(output.getAll()).containsPattern("INFO .*Signal dropped: the Exchange Workflow has closed")
      .doesNotContain("ERROR");
  }

  @Test
  void shouldSignalThatARecoveryIsOrdered() {
    // when
    signals.recoveryOrdered(SOME_EXCHANGE_ID);

    // then
    then(workflow).should().recoveryOrdered();
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportARecoveryOrderAClosedWorkflowCannotTake(CapturedOutput output) {
    // given
    willThrow(NOT_FOUND).given(workflow).recoveryOrdered();
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED));

    // when
    signals.recoveryOrdered(SOME_EXCHANGE_ID);

    // then
    assertThat(output.getAll()).containsPattern("ERROR .*Signal dropped: the Exchange Workflow has closed, so an "
      + "operator must carry out the order exchangeId=" + SOME_EXCHANGE_ID
      + " status=WORKFLOW_EXECUTION_STATUS_TERMINATED signal=\\[Recovery ordered]");
  }

  @Test
  void shouldSignalThatAShortfallIsSettled() {
    // when
    signals.shortfallSettled(SOME_EXCHANGE_ID, "shortfall-origin", true);

    // then
    then(workflow).should().shortfallSettled(new ShortfallSignal("shortfall-origin", true));
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldReportAShortfallAClosedWorkflowCannotTake(CapturedOutput output) {
    // given
    willThrow(NOT_FOUND).given(workflow).shortfallSettled(new ShortfallSignal("shortfall-origin", false));
    given(client.newUntypedWorkflowStub(WORKFLOW_ID)).willReturn(untyped);
    given(untyped.describe()).willReturn(described(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED));

    // when
    signals.shortfallSettled(SOME_EXCHANGE_ID, "shortfall-origin", false);

    // then
    assertThat(output.getAll()).containsPattern("ERROR .*Signal dropped: the Exchange Workflow has closed, so an "
      + "operator must carry on the return exchangeId=" + SOME_EXCHANGE_ID);
  }

  private static WorkflowExecutionDescription described(WorkflowExecutionStatus status) {
    var response = DescribeWorkflowExecutionResponse.newBuilder()
      .setWorkflowExecutionInfo(WorkflowExecutionInfo.newBuilder().setExecution(EXECUTION).setStatus(status))
      .build();
    return new WorkflowExecutionDescription(response, DefaultDataConverter.newDefaultInstance());
  }
}
