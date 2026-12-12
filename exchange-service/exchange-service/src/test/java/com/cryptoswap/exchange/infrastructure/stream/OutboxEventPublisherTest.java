package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.releaseDepositAddressCommand;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.SOME_STATUS_CHANGE_TIME;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SHORT_SELL_BACK;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.SOME_SURPLUS;
import static com.cryptoswap.exchange.test.fixtures.ConvertedReturnFixtures.sellBackSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_DEPOSIT_RECEIVED_POSTING;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRequest;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPosting;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAID_OUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_VENUE_FEES;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPosting;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.withdrawCommand;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURNED;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_FEE;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_LEFTOVER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.venueReturnReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPosting;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRequest;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.SOME_REFUND_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.addressScreeningRequest;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_DEPOSIT_SCREENING_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPosting;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.watchRequest;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnCompleted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.placeOrderCommand;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPosting;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVAL;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.extraDepositDropLoss;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOffOfADepositNoExchangeHolds;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.unassignedDepositDropLoss;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ApprovalAnswered;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeCreated;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RecoveryOrdered;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ReviewDecided;
import com.cryptoswap.exchange.domain.exchange.model.events.SellBackPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnSurplusPostingRequested;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.exchange.domain.writeoff.model.events.ShortfallWriteOffSettled;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffDue;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPostingRequested;
import com.cryptoswap.exchange.infrastructure.stream.mapper.ExchangeEventMapper;
import com.cryptoswap.exchange.infrastructure.workflow.ApprovalSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.ExtraDepositSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.RecoverySignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.RefundAddressSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ReviewSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ShortfallSignalEntry;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import io.namastack.outbox.Outbox;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

  private static final UUID SOME_WRITE_OFF_ID = UUID.fromString(
    "7d1c3a52-1f4e-4b7a-9c2d-5e6f7a8b9c0d");

  private static final ExchangeEventMapper MAPPER = Mappers.getMapper(ExchangeEventMapper.class);

  @Mock
  private Outbox outbox;

  private OutboxEventPublisher publisher;

  @BeforeEach
  void setUp() {
    publisher = new OutboxEventPublisher(outbox, MAPPER);
  }

  @Test
  void shouldAskForTheWorkflowOfACreatedExchangeKeyedByItsExchangeId() {
    // when
    publisher.publish(new ExchangeCreated(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE));

    // then
    then(outbox).should().schedule(new ExchangeWorkflowStart(SOME_EXCHANGE_ID, SOME_DEPOSIT_DEADLINE),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskForTheWorkflowToBeToldOfTheGuestsAnswerKeyedByTheExchangeId() {
    // when
    publisher.publish(new ApprovalAnswered(SOME_EXCHANGE_ID));

    // then
    then(outbox).should().schedule(new ApprovalSignalEntry(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldScheduleTheReviewSignalForTheWorkflow() {
    // when
    publisher.publish(new ReviewDecided(SOME_EXCHANGE_ID));

    // then
    then(outbox).should().schedule(new ReviewSignalEntry(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskForTheWorkflowToBeToldOfAGivenRefundAddressKeyedByTheExchangeId() {
    // when
    publisher.publish(new RefundAddressGiven(SOME_EXCHANGE_ID));

    // then
    then(outbox).should().schedule(new RefundAddressSignalEntry(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldPublishAStatusChangeAsItsContractKeyedByTheExchangeId() {
    // when
    publisher.publish(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.CONFIRMING,
      SOME_STATUS_CHANGE_TIME));

    // then
    then(outbox).should().schedule(confirmingStatusChanged(SOME_EXCHANGE_ID, SOME_STATUS_CHANGE_TIME),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForTheDepositReceivedPostingKeyedByTheExchangeId() {
    // when
    publisher
      .publish(new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC)));

    // then
    then(outbox).should().schedule(SOME_DEPOSIT_RECEIVED_POSTING, SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskComplianceServiceToScreenTheDepositKeyedByTheExchangeId() {
    // when
    publisher.publish(new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
      SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC)));

    // then
    then(outbox).should().schedule(SOME_DEPOSIT_SCREENING_REQUEST, SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskComplianceServiceToScreenTheRefundAddressKeyedByTheExchangeId() {
    // when
    publisher.publish(new AddressScreeningRequested(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, Asset.BTC,
      SOME_REFUND_ADDRESS));

    // then
    then(outbox).should().schedule(addressScreeningRequest(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE,
      Asset.BTC, SOME_REFUND_ADDRESS), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForAnUnassignedDepositsPostingKeyedByItsDepositAddress() {
    // given
    var confirmed = confirmingDeposit().confirmed(SOME_DEPOSIT_CLOCK).unassignedDeposit();
    var event = (UnassignedDepositPostingRequested) Objects.requireNonNull(
      confirmed.depositPostingTriggered(SOME_DEPOSIT_CLOCK).event());

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toPostingRequest(event), UNASSIGNED_ADDRESS);
  }

  @Test
  void shouldScheduleASignalToTheExtraDepositsWorkflowKeyedByTheExchange() {
    // when
    publisher.publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));

    // then
    then(outbox).should().schedule(new ExtraDepositSignalEntry(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForAnExtraDepositsPostingKeyedByTheExchange() {
    // given
    var event = new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, "ref", "Extra deposit received", List.of(
      new com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry(
        com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount.CUSTODY,
        com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide.DEBIT, cryptoAmount("1", Asset.ETH))));

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toPostingRequest(event), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskCustodyServiceForAnExtraDepositsReturnKeyedByTheExchange() {
    // given
    var event = new ExtraDepositReturnRequested(SOME_EXCHANGE_ID, "ref", EXTRA_TRANSFER_ID, SOME_DEPOSIT_ADDRESS,
      SOME_REFUND_ADDRESS, cryptoAmount("1", Asset.ETH));

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toTransferRequest(event), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskCustodyServiceForAReturnKeyedByTheDepositAddress() {
    // given
    var event = (UnassignedDepositReturnRequested) Objects.requireNonNull(depositPostingCompleted()
      .returnRequested(SOME_RETURN_ORDER, FEE_ESTIMATE, SOME_ACTION_CLOCK).event());

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toTransferRequest(event), UNASSIGNED_ADDRESS);
  }

  @Test
  void shouldAskLedgerServiceForAReturnsPostingKeyedByTheDepositAddress() {
    // given
    var event = (UnassignedDepositPostingRequested) Objects.requireNonNull(
      returnCompleted().returnPostingTriggered(SOME_DEPOSIT_CLOCK).event());

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toPostingRequest(event), UNASSIGNED_ADDRESS);
  }

  @Test
  void shouldAskCustodyServiceToSweepTheDepositKeyedByTheExchangeId() {
    // when
    publisher.publish(new SweepRequested(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT,
      SOME_FUNDING_ADDRESS));

    // then
    then(outbox).should().schedule(sweepRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.5", SOME_FUNDING_ADDRESS),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskVenueServiceToReportTheCreditKeyedByTheExchangeId() {
    // when
    publisher.publish(new VenueCreditRequested(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE, Asset.BTC,
      SOME_SWEEP_HASH));

    // then
    then(outbox).should().schedule(watchRequest(SOME_EXCHANGE_ID, com.cryptoswap.venue.api.model.Asset.BTC,
      SOME_SWEEP_HASH), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForTheSweepPostingKeyedByTheExchangeId() {
    // when
    publisher.publish(new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT,
      SOME_SWEEP_FEE));

    // then
    then(outbox).should().schedule(sweepPosting(SOME_EXCHANGE_ID, com.cryptoswap.ledger.api.model.Asset.BTC, "0.5",
      com.cryptoswap.ledger.api.model.Asset.BTC, "0.0001"), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskVenueServiceToPlaceAVenueOrderKeyedByTheExchangeId() {
    // when
    publisher.publish(new VenueOrderRequested(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, btc("0.5"),
      com.cryptoswap.exchange.domain.common.model.Asset.ETH));

    // then
    then(outbox).should().schedule(placeOrderCommand(SOME_EXCHANGE_ID, 1, "0.5"), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForAVenueOrdersPostingKeyedByTheExchangeId() {
    // when
    publisher.publish(new VenueOrderPostingRequested(SOME_EXCHANGE_ID, FIRST_ORDER_POSTING_REFERENCE, 1, btc("0"),
      eth("0"), eth("0"), btc("0.01")));

    // then
    then(outbox).should().schedule(venueOrderPosting(SOME_EXCHANGE_ID, 1, List.of(
      debit(Account.OWED_TO_GUESTS, com.cryptoswap.ledger.api.model.Asset.BTC, "0.01"),
      credit(Account.MARGIN, com.cryptoswap.ledger.api.model.Asset.BTC, "0.01"))), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskVenueServiceToWithdrawThePayoutKeyedByTheExchangeId() {
    // when
    publisher.publish(new PayoutRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT,
      SOME_RECIPIENT_ADDRESS));

    // then
    then(outbox).should().schedule(withdrawCommand(SOME_EXCHANGE_ID, "8.07470021", SOME_RECIPIENT_ADDRESS),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskCustodyServiceToReleaseTheDepositAddressKeyedByTheExchangeId() {
    // when
    publisher.publish(new DepositAddressReleaseRequested(SOME_EXCHANGE_ID));

    // then
    then(outbox).should().schedule(releaseDepositAddressCommand(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForThePayoutPostingKeyedByTheExchangeId() {
    // when
    publisher.publish(new PayoutPostingRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_POSTING_REFERENCE, SOME_PAID_OUT,
      SOME_PAYOUT_FEE, SOME_PAYOUT_VENUE_FEES, SOME_PAYOUT_MARGIN));

    // then
    then(outbox).should().schedule(payoutPosting(SOME_EXCHANGE_ID, "8.07430021", "0.0004", "0.0081234",
      "0.04057639"),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskCustodyServiceForTheRefundKeyedByTheExchangeId() {
    // when
    publisher.publish(new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_ADDRESS));

    // then
    then(outbox).should().schedule(refundRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.4999", SOME_REFUND_ADDRESS),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForTheRefundPostingKeyedByTheExchangeId() {
    // when
    publisher.publish(new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE,
      new CryptoAmount(new BigDecimal("0.5"), Asset.BTC), SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_NETWORK_FEE));

    // then
    then(outbox).should().schedule(refundPosting(SOME_EXCHANGE_ID, com.cryptoswap.ledger.api.model.Asset.BTC, "0.5",
      "0.4999", "0.0001", "0.00009"), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskCustodyServiceForTheMoveToTheHoldingWalletKeyedByTheExchangeId() {
    // when
    publisher.publish(new HoldingMoveRequested(SOME_EXCHANGE_ID, SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT));

    // then
    then(outbox).should().schedule(holdingMoveRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.4999"),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForTheMovesPostingKeyedByTheExchangeId() {
    // when
    publisher.publish(new HoldingPostingRequested(SOME_EXCHANGE_ID, SOME_HOLDING_POSTING_REFERENCE,
      SOME_MOVED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_NETWORK_FEE));

    // then
    then(outbox).should().schedule(holdingPosting(SOME_EXCHANGE_ID, com.cryptoswap.ledger.api.model.Asset.BTC,
      "0.4999", "0.0001", "0.00009"), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldWriteNothingForATransitionWithNoEvent() {
    // when
    publisher.publish(null);

    // then
    then(outbox).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnEventWithNoOutboxEntry() {
    // given
    StateChangedEvent unknown = new Unknown(SOME_EXCHANGE_ID);

    // when / then
    assertThatThrownBy(() -> publisher.publish(unknown))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbox entry for Unknown");
    then(outbox).shouldHaveNoInteractions();
  }

  private record Unknown(UUID publicId) implements StateChangedEvent {
  }

  @Test
  void shouldScheduleTheShortfallSignalForTheExchangesWorkflow() {
    // when
    publisher.publish(new ShortfallWriteOffSettled(SOME_WRITE_OFF_ID, SOME_EXCHANGE_ID, "shortfall-origin", false));

    // then
    then(outbox).should().schedule(new ShortfallSignalEntry(SOME_EXCHANGE_ID, "shortfall-origin", false),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldScheduleTheRecoverySignalForTheWorkflow() {
    // when
    publisher.publish(new RecoveryOrdered(SOME_EXCHANGE_ID));

    // then
    then(outbox).should().schedule(new RecoverySignalEntry(SOME_EXCHANGE_ID), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskVenueServiceToWithdrawTheReturnToTheRefundAddressKeyedByTheExchangeId() {
    // when
    publisher.publish(new VenueReturnRequested(SOME_EXCHANGE_ID, venueReturnReference(SOME_EXCHANGE_ID),
      SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS));

    // then
    then(outbox).should().schedule(new WithdrawCommand(SOME_EXCHANGE_ID, venueReturnReference(SOME_EXCHANGE_ID),
      com.cryptoswap.venue.api.model.Asset.BTC, SOME_SWEPT_AMOUNT.value(), SOME_REFUND_ADDRESS),
      SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForTheReturnPostingKeyedByTheExchangeId() {
    // when
    publisher.publish(new VenueReturnPostingRequested(SOME_EXCHANGE_ID, venueReturnPostingReference(SOME_EXCHANGE_ID),
      SOME_RETURNED, SOME_RETURN_FEE,
      SOME_RETURN_LEFTOVER));

    // then
    then(outbox).should().schedule(PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(venueReturnPostingReference(SOME_EXCHANGE_ID))
      .description("Return from the Venue to the Guest")
      .entries(List.of(
        btcEntry(Account.OWED_TO_GUESTS, Side.DEBIT, "0.49998"), btcEntry(Account.VENUE, Side.CREDIT, "0.49998"),
        btcEntry(Account.NETWORK_FEES, Side.DEBIT, "0.00002"), btcEntry(Account.VENUE, Side.CREDIT, "0.00002"),
        btcEntry(Account.OWED_TO_GUESTS, Side.DEBIT, "0.00002"),
        btcEntry(Account.NETWORK_FEES, Side.CREDIT, "0.00002")))
      .build(), SOME_EXCHANGE_ID.toString());
  }

  private static PostingEntry btcEntry(Account account, Side side, String amount) {
    return new PostingEntry(account, side, com.cryptoswap.ledger.api.model.Asset.BTC, new BigDecimal(amount));
  }

  @Test
  void shouldScheduleADueWriteOffKeyedByItsExchange() {
    // given
    var loss = extraDepositDropLoss(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, WRITE_OFF_AMOUNT);

    // when
    publisher.publish(new WriteOffDue(SOME_EXCHANGE_ID, loss));

    // then
    then(outbox).should().schedule(WriteOffDueEntry.of(loss), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldScheduleADueWriteOffKeyedByItsDepositAddressWhenNoExchangeHoldsIt() {
    // given
    var loss = unassignedDepositDropLoss(SOME_TRANSFER_ID, WRITE_OFF_DEPOSIT_ADDRESS, WRITE_OFF_AMOUNT);

    // when
    publisher.publish(new WriteOffDue(UUID.randomUUID(), loss));

    // then
    then(outbox).should().schedule(WriteOffDueEntry.of(loss), WRITE_OFF_DEPOSIT_ADDRESS);
  }

  @Test
  void shouldAskLedgerServiceForASellBacksPostingKeyedByTheExchangeId() {
    // given
    var event = (SellBackPostingRequested) Objects.requireNonNull(sellBackSettledExchange(SHORT_SELL_BACK)
      .requestSellBackPosting(SOME_SWEEP_CLOCK).event());

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toPostingRequest(event), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForASurplusPostingKeyedByTheExchangeId() {
    // given
    var event = new VenueReturnSurplusPostingRequested(SOME_EXCHANGE_ID, "surplus", SOME_SURPLUS);

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toPostingRequest(event), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForAWriteOffsPostingKeyedByItsExchange() {
    // given
    var event = (WriteOffPostingRequested) Objects.requireNonNull(
      pendingWriteOff().ordered(APPROVAL, SOME_ACTION_CLOCK).event());

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toPostingRequest(event), SOME_EXCHANGE_ID.toString());
  }

  @Test
  void shouldAskLedgerServiceForAWriteOffsPostingKeyedByItsDepositAddressWhenNoExchangeHoldsIt() {
    // given
    var event = (WriteOffPostingRequested) Objects.requireNonNull(
      pendingWriteOffOfADepositNoExchangeHolds().ordered(APPROVAL, SOME_ACTION_CLOCK).event());

    // when
    publisher.publish(event);

    // then
    then(outbox).should().schedule(MAPPER.toPostingRequest(event), WRITE_OFF_DEPOSIT_ADDRESS);
  }
}
