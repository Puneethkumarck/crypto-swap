package com.cryptoswap.exchange.infrastructure.stream.mapper;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.releaseDepositAddressCommand;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_DEPOSIT_RECEIVED_POSTING;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.depositReceivedPosting;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRequest;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPosting;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundRequest;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAID_OUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_VENUE_FEES;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPosting;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.twoOrdersPaidOutExchange;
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
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningRequest;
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
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.confirmingDeposit;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnCompleted;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_SECOND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_POSTING_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.btc;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.eth;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.firstOrderSettledExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.placeOrderCommand;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPosting;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVAL;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_REASON;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOff;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.pendingWriteOffOfADepositNoExchangeHolds;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.events.AddressScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositAddressReleaseRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.DepositScreeningRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingMoveRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.HoldingPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.PayoutRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SellBackPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.SweepRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueCreditRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueOrderRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.VenueReturnSurplusPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositPostingRequested;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.events.UnassignedDepositReturnRequested;
import com.cryptoswap.exchange.domain.writeoff.model.events.WriteOffPostingRequested;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;

class ExchangeEventMapperTest {

  private static final class LedgerAsset {

    static final com.cryptoswap.ledger.api.model.Asset BTC = com.cryptoswap.ledger.api.model.Asset.BTC;
    static final com.cryptoswap.ledger.api.model.Asset ETH = com.cryptoswap.ledger.api.model.Asset.ETH;
    static final com.cryptoswap.ledger.api.model.Asset USDT = com.cryptoswap.ledger.api.model.Asset.USDT;
  }

  private static final ExchangeEventMapper MAPPER = Mappers.getMapper(ExchangeEventMapper.class);

  @Test
  void shouldMapAStatusChangeToItsContract() {
    // given
    var changedAt = Instant.parse("2026-12-02T11:25:30.123456Z");
    var expected = new ExchangeStatusChangedEvent(SOME_EXCHANGE_ID, ExchangeStatus.VERIFYING, changedAt);

    // when
    var actual = MAPPER.toEvent(new ExchangeStatusChanged(SOME_EXCHANGE_ID, Exchange.Status.VERIFYING, changedAt));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAConfirmedDepositToAPostingOfTheAmountAtCustodyOwedToTheGuest() {
    // given
    var event = new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("0.5", Asset.BTC));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_DEPOSIT_RECEIVED_POSTING);
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldPostEachAssetAsTheLedgerNamesIt(Asset asset) {
    // given
    var event = new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE, cryptoAmount("1.5", asset));
    var expected = depositReceivedPosting(SOME_EXCHANGE_ID, "1.5",
      com.cryptoswap.ledger.api.model.Asset.valueOf(asset.name()));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapARequestedScreeningToTheScreeningRequest() {
    // given
    var event = new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
      SOME_TRANSACTION_HASH, cryptoAmount("0.5", Asset.BTC));

    // when
    var actual = MAPPER.toScreeningRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(SOME_DEPOSIT_SCREENING_REQUEST);
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldMapARequestedRefundScreeningToTheAddressScreeningRequest(Asset asset) {
    // given
    var event = new AddressScreeningRequested(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, asset,
      SOME_REFUND_ADDRESS);
    var expected = addressScreeningRequest(SOME_EXCHANGE_ID, SOME_REFUND_SCREENING_REFERENCE, asset,
      SOME_REFUND_ADDRESS);

    // when
    var actual = MAPPER.toAddressScreeningRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldScreenEachAssetAsComplianceServiceNamesIt(Asset asset) {
    // given
    var event = new DepositScreeningRequested(SOME_EXCHANGE_ID, SOME_SCREENING_REFERENCE, SOME_DEPOSIT_ADDRESS,
      SOME_TRANSACTION_HASH, cryptoAmount("1.5", asset));
    var expected = depositScreeningRequest(SOME_EXCHANGE_ID, SOME_DEPOSIT_ADDRESS, SOME_TRANSACTION_HASH, "1.5",
      com.cryptoswap.compliance.api.model.Asset.valueOf(asset.name()));

    // when
    var actual = MAPPER.toScreeningRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"BTC,BTC", "ETH,ETH", "USDT,USDT_ERC20", "USDC,USDC_ERC20"})
  void shouldAskCustodyServiceToSweepTheAmountToTheFundingAddress(Asset asset, AssetCode code) {
    // given
    var event = new SweepRequested(SOME_EXCHANGE_ID, SOME_SWEEP_REFERENCE, cryptoAmount("1.5", asset),
      SOME_FUNDING_ADDRESS);

    // when
    var actual = MAPPER.toTransferRequest(event);

    // then
    assertThat(actual).isEqualTo(sweepRequest(SOME_EXCHANGE_ID, code, "1.5", SOME_FUNDING_ADDRESS));
  }

  @ParameterizedTest
  @EnumSource(Asset.class)
  void shouldAskVenueServiceToWatchTheSweepTransactionInItsAsset(Asset asset) {
    // given
    var event = new VenueCreditRequested(SOME_EXCHANGE_ID, SOME_VENUE_CREDIT_REFERENCE, asset, SOME_SWEEP_HASH);

    // when
    var actual = MAPPER.toWatchRequest(event);

    // then
    assertThat(actual).isEqualTo(watchRequest(SOME_EXCHANGE_ID,
      com.cryptoswap.venue.api.model.Asset.valueOf(asset.name()), SOME_SWEEP_HASH));
  }

  @Test
  void shouldPostTheSweepFromCustodyToTheVenueAndItsFeeAsANetworkFee() {
    // given
    var event = new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT,
      SOME_SWEEP_FEE);

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(sweepPosting(SOME_EXCHANGE_ID,
      com.cryptoswap.ledger.api.model.Asset.BTC, "0.5", com.cryptoswap.ledger.api.model.Asset.BTC, "0.0001"));
  }

  @Test
  void shouldPostTheFeeOfAnErc20SweepInEthSoEachAssetBalances() {
    // given
    var event = new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE,
      cryptoAmount("123.45", Asset.USDT), cryptoAmount("0.002", Asset.ETH));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(sweepPosting(SOME_EXCHANGE_ID,
      com.cryptoswap.ledger.api.model.Asset.USDT, "123.45", com.cryptoswap.ledger.api.model.Asset.ETH, "0.002"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"none", "0"})
  void shouldPostOnlyTheMoveWhenNoFeeWasPaid(String fee) {
    // given
    var event = new SweepPostingRequested(SOME_EXCHANGE_ID, SOME_SWEEP_POSTING_REFERENCE, SOME_SWEPT_AMOUNT,
      fee.equals("none") ? null : cryptoAmount(fee, Asset.BTC));
    var expected = postingRequestedEventBuilder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_SWEEP_POSTING_REFERENCE)
      .description("Sweep to the Venue")
      .entries(List.of(debit(Account.VENUE, com.cryptoswap.ledger.api.model.Asset.BTC, "0.5"),
        credit(Account.CUSTODY, com.cryptoswap.ledger.api.model.Asset.BTC, "0.5")))
      .build();

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldAskVenueServiceToSellTheOrdersAmountForTheAssetToReceive() {
    // given
    var event = new VenueOrderRequested(SOME_EXCHANGE_ID, FIRST_ORDER_REFERENCE, btc("0.5"), Asset.ETH);

    // when
    var actual = MAPPER.toPlaceOrderCommand(event);

    // then
    assertThat(actual).isEqualTo(placeOrderCommand(SOME_EXCHANGE_ID, 1, "0.5"));
  }

  @Test
  void shouldPostTheFillTheFeeAndTheLeftoverOfAVenueOrder() {
    // given
    var event = new VenueOrderPostingRequested(SOME_EXCHANGE_ID, FIRST_ORDER_POSTING_REFERENCE, 1, btc("0.3"),
      eth("4.8"), eth("0.0048"), btc("0.01"));
    var expected = venueOrderPosting(SOME_EXCHANGE_ID, 1, List.of(
      debit(Account.OWED_TO_GUESTS, LedgerAsset.BTC, "0.3"), credit(Account.VENUE, LedgerAsset.BTC, "0.3"),
      debit(Account.VENUE, LedgerAsset.ETH, "4.8"), credit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "4.8"),
      debit(Account.VENUE_FEES, LedgerAsset.ETH, "0.0048"), credit(Account.VENUE, LedgerAsset.ETH, "0.0048"),
      debit(Account.OWED_TO_GUESTS, LedgerAsset.BTC, "0.01"), credit(Account.MARGIN, LedgerAsset.BTC, "0.01")));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldLeaveOutTheEntriesOfFiguresThatAreZero() {
    // given
    var event = new VenueOrderPostingRequested(SOME_EXCHANGE_ID, FIRST_ORDER_POSTING_REFERENCE, 1, btc("0"),
      eth("0"), eth("0"), btc("0.00001"));
    var expected = venueOrderPosting(SOME_EXCHANGE_ID, 1, List.of(
      debit(Account.OWED_TO_GUESTS, LedgerAsset.BTC, "0.00001"), credit(Account.MARGIN, LedgerAsset.BTC, "0.00001")));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldAskVenueServiceToWithdrawThePayoutToTheRecipientAddress() {
    // given
    var event = new PayoutRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT,
      SOME_RECIPIENT_ADDRESS);

    // when
    var actual = MAPPER.toWithdrawCommand(event);

    // then
    assertThat(actual).isEqualTo(withdrawCommand(SOME_EXCHANGE_ID, "8.07470021", SOME_RECIPIENT_ADDRESS));
  }

  @Test
  void shouldAskCustodyServiceToReleaseTheDepositAddressOfTheExchange() {
    // given
    var event = new DepositAddressReleaseRequested(SOME_EXCHANGE_ID);

    // when
    var actual = MAPPER.toReleaseCommand(event);

    // then
    assertThat(actual).isEqualTo(releaseDepositAddressCommand(SOME_EXCHANGE_ID));
  }

  @Test
  void shouldPostWhatTheGuestReceivedTheFeesPaidAndWithheldAndTheMargin() {
    // given
    var event = new PayoutPostingRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_POSTING_REFERENCE, SOME_PAID_OUT,
      SOME_PAYOUT_FEE, SOME_PAYOUT_VENUE_FEES, SOME_PAYOUT_MARGIN);

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(payoutPosting(SOME_EXCHANGE_ID, "8.07430021", "0.0004",
      "0.0081234", "0.04057639"));
  }

  @Test
  void shouldLeaveOutBothNetworkFeeEntriesOfAPayoutWhenItIsZero() {
    // given
    var event = new PayoutPostingRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_POSTING_REFERENCE, eth("8"), eth("0"),
      eth("0.008"), eth("0.1234"));
    var expected = PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_PAYOUT_POSTING_REFERENCE)
      .description("Payout to the Guest")
      .entries(List.of(debit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "8"), credit(Account.VENUE, LedgerAsset.ETH, "8"),
        debit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "0.008"), credit(Account.VENUE_FEES, LedgerAsset.ETH, "0.008"),
        debit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "0.1234"), credit(Account.MARGIN, LedgerAsset.ETH, "0.1234")))
      .build();

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldAskCustodyServiceToRefundTheAmountToTheRefundAddress() {
    // given
    var event = new RefundRequested(SOME_EXCHANGE_ID, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_ADDRESS);

    // when
    var actual = MAPPER.toTransferRequest(event);

    // then
    assertThat(actual).isEqualTo(refundRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.4999", SOME_REFUND_ADDRESS));
  }

  @Test
  void shouldPostTheRefundTheAmountWithheldAndTheFeeReportedWithNoMargin() {
    // given
    var event = new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE, btc("0.5"),
      SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_NETWORK_FEE);

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(refundPosting(SOME_EXCHANGE_ID, LedgerAsset.BTC, "0.5",
      "0.4999", "0.0001", "0.00009"));
  }

  @Test
  void shouldPostATokenRefundWholeWithItsEthFee() {
    // given
    var event = new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE,
      cryptoAmount("50", Asset.USDT), cryptoAmount("50", Asset.USDT), cryptoAmount("0", Asset.USDT),
      eth("0.002"));
    var expected = PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFUND_POSTING_REFERENCE)
      .description("Refund to the Guest")
      .entries(List.of(debit(Account.OWED_TO_GUESTS, LedgerAsset.USDT, "50"),
        credit(Account.CUSTODY, LedgerAsset.USDT, "50"), debit(Account.NETWORK_FEES, LedgerAsset.ETH, "0.002"),
        credit(Account.CUSTODY, LedgerAsset.ETH, "0.002")))
      .build();

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(expected);
  }

  @Test
  void shouldAskCustodyServiceToMoveTheDepositToTheHoldingWallet() {
    // given
    var event = new HoldingMoveRequested(SOME_EXCHANGE_ID, SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT);

    // when
    var actual = MAPPER.toTransferRequest(event);

    // then
    assertThat(actual).isEqualTo(holdingMoveRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.4999"));
  }

  @Test
  void shouldPostTheMoveTheAmountWithheldAndTheFeeReported() {
    // given
    var event = new HoldingPostingRequested(SOME_EXCHANGE_ID, SOME_HOLDING_POSTING_REFERENCE, SOME_MOVED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_NETWORK_FEE);

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(holdingPosting(SOME_EXCHANGE_ID, LedgerAsset.BTC, "0.4999", "0.0001", "0.00009"));
  }

  @Test
  void shouldPostATokenMoveWholeWithItsEthFeeAndNothingWithheld() {
    // given
    var event = new HoldingPostingRequested(SOME_EXCHANGE_ID, SOME_HOLDING_POSTING_REFERENCE,
      cryptoAmount("50", Asset.USDT), cryptoAmount("0", Asset.USDT), eth("0.002"));
    var expected = PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_HOLDING_POSTING_REFERENCE)
      .description("Move to the holding wallet")
      .entries(List.of(debit(Account.HOLDING_WALLET, LedgerAsset.USDT, "50"),
        credit(Account.CUSTODY, LedgerAsset.USDT, "50"), debit(Account.NETWORK_FEES, LedgerAsset.ETH, "0.002"),
        credit(Account.CUSTODY, LedgerAsset.ETH, "0.002")))
      .build();

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(expected);
  }

  @Test
  void shouldAskCustodyServiceToRefundFromTheHoldingWallet() {
    // given
    var event = new RefundRequested(SOME_EXCHANGE_ID, SOME_HOLDING_REFUND_REFERENCE, SOME_HOLDING_REFUNDED_AMOUNT,
      SOME_REFUND_ADDRESS, true);

    // when
    var actual = MAPPER.toTransferRequest(event);

    // then
    assertThat(actual).isEqualTo(holdingRefundRequest(SOME_EXCHANGE_ID, AssetCode.BTC, "0.4998",
      SOME_REFUND_ADDRESS));
  }

  @Test
  void shouldPostARefundFromTheHoldingWalletAgainstTheAmountMoved() {
    // given
    var event = new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE, SOME_MOVED_AMOUNT,
      SOME_HOLDING_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, btc("0.00008"), true);
    var expected = PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_REFUND_POSTING_REFERENCE)
      .description("Refund to the Guest")
      .entries(List.of(debit(Account.OWED_TO_GUESTS, LedgerAsset.BTC, "0.4999"),
        credit(Account.HOLDING_WALLET, LedgerAsset.BTC, "0.4998"),
        credit(Account.NETWORK_FEES, LedgerAsset.BTC, "0.0001"),
        debit(Account.NETWORK_FEES, LedgerAsset.BTC, "0.00008"),
        credit(Account.HOLDING_WALLET, LedgerAsset.BTC, "0.00008")))
      .build();

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(expected);
  }

  @Test
  void shouldOweTheGuestNothingOnceAClaimFromTheHoldingWalletIsPosted() {
    // given
    var deposit = MAPPER.toPostingRequest(new DepositPostingRequested(SOME_EXCHANGE_ID, SOME_POSTING_REFERENCE,
      cryptoAmount("0.5", Asset.BTC)));
    var move = MAPPER.toPostingRequest(new HoldingPostingRequested(SOME_EXCHANGE_ID, SOME_HOLDING_POSTING_REFERENCE,
      SOME_MOVED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_HOLDING_MOVE_NETWORK_FEE));
    var refund = new RefundPostingRequested(SOME_EXCHANGE_ID, SOME_REFUND_POSTING_REFERENCE, SOME_MOVED_AMOUNT,
      SOME_HOLDING_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, btc("0.00008"), true);

    // when
    var actual = MAPPER.toPostingRequest(refund);

    // then
    assertThat(balances(LedgerAsset.BTC, List.of(deposit, move, actual), Account.OWED_TO_GUESTS))
      .usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(Map.of(Account.OWED_TO_GUESTS, BigDecimal.ZERO));
  }

  @Test
  void shouldLeaveOutTheVenueFeeEntriesOfAPayoutWhenTheyAreZero() {
    // given
    var event = new PayoutPostingRequested(SOME_EXCHANGE_ID, SOME_PAYOUT_POSTING_REFERENCE, eth("8"), eth("0.0004"),
      eth("0"), eth("0.1234"));
    var expected = PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference(SOME_PAYOUT_POSTING_REFERENCE)
      .description("Payout to the Guest")
      .entries(List.of(debit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "8"), credit(Account.VENUE, LedgerAsset.ETH, "8"),
        debit(Account.NETWORK_FEES, LedgerAsset.ETH, "0.0004"), credit(Account.VENUE, LedgerAsset.ETH, "0.0004"),
        debit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "0.0004"),
        credit(Account.NETWORK_FEES, LedgerAsset.ETH, "0.0004"),
        debit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "0.1234"), credit(Account.MARGIN, LedgerAsset.ETH, "0.1234")))
      .build();

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldLeaveNothingOwedToTheGuestNorInTheFeeAccountsAcrossTheFillAndPayoutPostings() {
    // given
    var firstSettled = firstOrderSettledExchange(PART_FILLED_ORDER);
    var firstFill = MAPPER.toPostingRequest((VenueOrderPostingRequested) Objects.requireNonNull(
      firstSettled.requestVenueOrderPosting(1, SOME_SWEEP_CLOCK).event()));
    var secondSettled = settled(secondOrderingExchange(), 2, FILLED_SECOND_ORDER);
    var secondFill = MAPPER.toPostingRequest((VenueOrderPostingRequested) Objects.requireNonNull(
      secondSettled.requestVenueOrderPosting(2, SOME_SWEEP_CLOCK).event()));
    var paid = twoOrdersPaidOutExchange();
    var event = (PayoutPostingRequested) Objects.requireNonNull(paid.requestPayoutPosting(SOME_SWEEP_CLOCK).event());

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(ethBalances(List.of(firstFill, secondFill, actual), Account.OWED_TO_GUESTS, Account.VENUE_FEES,
      Account.NETWORK_FEES))
      .usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(Map.of(Account.OWED_TO_GUESTS, BigDecimal.ZERO, Account.VENUE_FEES, BigDecimal.ZERO,
        Account.NETWORK_FEES, BigDecimal.ZERO));
  }

  @Nested
  class UnassignedDepositTests {

    private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
    private static final com.cryptoswap.ledger.api.model.Asset LEDGER_BTC = com.cryptoswap.ledger.api.model.Asset.BTC;

    @Test
    void shouldMapAConfirmedDepositToAPostingAtCustodyOwedToUnknownSenders() {
      // given
      var confirmed = confirmingDeposit().confirmed(SOME_DEPOSIT_CLOCK).unassignedDeposit();
      var event = (UnassignedDepositPostingRequested) confirmed.depositPostingTriggered(SOME_DEPOSIT_CLOCK).event();
      var expected = PostingRequestedEvent.builder()
        .depositAddress(UNASSIGNED_ADDRESS)
        .reference(KEY + ":DEPOSIT_POSTING_TRIGGERED")
        .description(UnassignedDeposit.DEPOSIT_RECEIVED)
        .entries(List.of(
          new PostingEntry(Account.CUSTODY, Side.DEBIT, LEDGER_BTC, new BigDecimal("0.01")),
          new PostingEntry(Account.OWED_TO_UNKNOWN_SENDERS, Side.CREDIT, LEDGER_BTC, new BigDecimal("0.01"))))
        .build();

      // when
      var actual = MAPPER.toPostingRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMapABtcReturnToFiveEntriesInBtc() {
      // given
      var event = (UnassignedDepositPostingRequested) returnCompleted().returnPostingTriggered(SOME_DEPOSIT_CLOCK)
        .event();
      var expected = returnPosting(List.of(
        new PostingEntry(Account.OWED_TO_UNKNOWN_SENDERS, Side.DEBIT, LEDGER_BTC, new BigDecimal("0.01")),
        new PostingEntry(Account.CUSTODY, Side.CREDIT, LEDGER_BTC, new BigDecimal("0.00995")),
        new PostingEntry(Account.NETWORK_FEES, Side.CREDIT, LEDGER_BTC, new BigDecimal("0.00005")),
        new PostingEntry(Account.NETWORK_FEES, Side.DEBIT, LEDGER_BTC, new BigDecimal("0.00004")),
        new PostingEntry(Account.CUSTODY, Side.CREDIT, LEDGER_BTC, new BigDecimal("0.00004"))));

      // when
      var actual = MAPPER.toPostingRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMapATokenReturnWholeWithItsEthFee() {
      // given
      var event = tokenReturnPosting(cryptoAmount("0.002", Asset.ETH));
      var usdt = com.cryptoswap.ledger.api.model.Asset.USDT;
      var expected = returnPosting(List.of(
        new PostingEntry(Account.OWED_TO_UNKNOWN_SENDERS, Side.DEBIT, usdt, new BigDecimal("100")),
        new PostingEntry(Account.CUSTODY, Side.CREDIT, usdt, new BigDecimal("100")),
        new PostingEntry(Account.NETWORK_FEES, Side.DEBIT, com.cryptoswap.ledger.api.model.Asset.ETH,
          new BigDecimal("0.002")),
        new PostingEntry(Account.CUSTODY, Side.CREDIT, com.cryptoswap.ledger.api.model.Asset.ETH,
          new BigDecimal("0.002"))));

      // when
      var actual = MAPPER.toPostingRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(expected);
    }

    @Test
    void shouldMapATokenReturnWithNoFeeReportedToTwoEntries() {
      // given
      var event = tokenReturnPosting(null);
      var usdt = com.cryptoswap.ledger.api.model.Asset.USDT;
      var expected = returnPosting(List.of(
        new PostingEntry(Account.OWED_TO_UNKNOWN_SENDERS, Side.DEBIT, usdt, new BigDecimal("100")),
        new PostingEntry(Account.CUSTODY, Side.CREDIT, usdt, new BigDecimal("100"))));

      // when
      var actual = MAPPER.toPostingRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(expected);
    }

    @Test
    void shouldMapAReturnToATransferRequestOfTheDepositWithNoExchange() {
      // given
      var event = (UnassignedDepositReturnRequested) depositPostingCompleted()
        .returnRequested(SOME_RETURN_ORDER, cryptoAmount("0.00005", Asset.BTC), SOME_ACTION_CLOCK).event();
      var expected = new RequestTransferCommand(KEY + ":RETURN_TRIGGERED:1", TransferPurpose.RETURN_DEPOSIT, null,
        AssetCode.BTC, new BigDecimal("0.00995"), RETURN_ADDRESS, SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);

      // when
      var actual = MAPPER.toTransferRequest(Objects.requireNonNull(event));

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldAskForTheReturnOfAnExtraDepositNamedByItsTransferAndAddressForTheExchange() {
      // given
      var event = new ExtraDepositReturnRequested(SOME_EXCHANGE_ID, "ref:RETURN:1", "extra-transfer",
        "0xdeposit", "0xguest", cryptoAmount("125.5", Asset.USDT));
      var expected = new RequestTransferCommand("ref:RETURN:1", TransferPurpose.RETURN_DEPOSIT, SOME_EXCHANGE_ID,
        AssetCode.USDT_ERC20, new BigDecimal("125.5"), "0xguest", "extra-transfer", "0xdeposit");

      // when
      var actual = MAPPER.toTransferRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldAskForAnExtraDepositsPostingWithItsEntriesForTheExchange() {
      // given
      var event = new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, "ref:DEPOSIT:1", "Extra deposit received",
        List.of(new com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry(
          com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount.CUSTODY,
          com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide.DEBIT, cryptoAmount("1.25", Asset.ETH)),
          new com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry(
            com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount.OWED_TO_GUESTS,
            com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide.CREDIT, cryptoAmount("1.25", Asset.ETH))));
      var expected = PostingRequestedEvent.builder()
        .exchangeId(SOME_EXCHANGE_ID)
        .reference("ref:DEPOSIT:1")
        .description("Extra deposit received")
        .entries(List.of(new PostingEntry(Account.CUSTODY, Side.DEBIT, com.cryptoswap.ledger.api.model.Asset.ETH,
          new BigDecimal("1.25")),
          new PostingEntry(Account.OWED_TO_GUESTS, Side.CREDIT,
            com.cryptoswap.ledger.api.model.Asset.ETH, new BigDecimal("1.25"))))
        .build();

      // when
      var actual = MAPPER.toPostingRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(Asset.class)
    void shouldNameEachAssetAsCustodyServiceDoes(Asset asset) {
      // when
      var actual = MAPPER.toAssetCode(asset);

      // then
      assertThat(actual).isEqualTo(switch (asset) {
        case BTC -> AssetCode.BTC;
        case ETH -> AssetCode.ETH;
        case USDT -> AssetCode.USDT_ERC20;
        case USDC -> AssetCode.USDC_ERC20;
      });
    }

    private UnassignedDepositPostingRequested tokenReturnPosting(
      @Nullable CryptoAmount fee) {
      var completed = depositPostingCompleted(cryptoAmount("100", Asset.USDT))
        .returnRequested(SOME_RETURN_ORDER, null, SOME_ACTION_CLOCK).unassignedDeposit()
        .returnCompleted(RETURN_HASH, fee, SOME_DEPOSIT_CLOCK).unassignedDeposit();
      return (UnassignedDepositPostingRequested) Objects.requireNonNull(
        completed.returnPostingTriggered(SOME_DEPOSIT_CLOCK).event());
    }

    private PostingRequestedEvent returnPosting(List<PostingEntry> entries) {
      return PostingRequestedEvent.builder()
        .depositAddress(UNASSIGNED_ADDRESS)
        .reference(KEY + ":RETURN_POSTING_TRIGGERED:1")
        .description(UnassignedDeposit.DEPOSIT_RETURNED)
        .entries(entries)
        .build();
    }
  }

  private static Map<Account, BigDecimal> ethBalances(List<PostingRequestedEvent> postings, Account... accounts) {
    return balances(LedgerAsset.ETH, postings, accounts);
  }

  private static Map<Account, BigDecimal> balances(com.cryptoswap.ledger.api.model.Asset asset,
    List<PostingRequestedEvent> postings,
    Account... accounts) {
    var balances = new EnumMap<Account, BigDecimal>(Account.class);
    for (var account : accounts) {
      balances.put(account, postings.stream()
        .flatMap(posting -> posting.entries().stream())
        .filter(entry -> entry.account() == account && entry.asset() == asset)
        .map(entry -> entry.side() == Side.DEBIT ? entry.amount() : entry.amount().negate())
        .reduce(BigDecimal.ZERO, BigDecimal::add));
    }
    return balances;
  }

  @Test
  void shouldMapARequestedReturnToAWithdrawalToTheRefundAddress() {
    // when
    var actual = MAPPER.toWithdrawCommand(new VenueReturnRequested(SOME_EXCHANGE_ID,
      venueReturnReference(SOME_EXCHANGE_ID), SOME_SWEPT_AMOUNT, SOME_REFUND_ADDRESS));

    // then
    assertThat(actual).isEqualTo(new WithdrawCommand(SOME_EXCHANGE_ID, venueReturnReference(SOME_EXCHANGE_ID),
      com.cryptoswap.venue.api.model.Asset.BTC, new BigDecimal("0.5"), SOME_REFUND_ADDRESS));
  }

  @Test
  void shouldMapTheFirstSellBacksPostingWithTheForwardVenueFeesWithheld() {
    // given
    var event = new SellBackPostingRequested(SOME_EXCHANGE_ID, "sell-back-posting", 2,
      new CryptoAmount(new BigDecimal("8.1152766"), Asset.ETH), new CryptoAmount(new BigDecimal("0.49"), Asset.BTC),
      new CryptoAmount(new BigDecimal("0.0005"), Asset.BTC), new CryptoAmount(new BigDecimal("0.0000001"), Asset.ETH),
      new CryptoAmount(new BigDecimal("0.0081234"), Asset.ETH));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference("sell-back-posting")
      .description("Sell-back 2 of a converted deposit")
      .entries(List.of(
        new PostingEntry(Account.OWED_TO_GUESTS, Side.DEBIT, LedgerAsset.ETH, new BigDecimal("8.1152766")),
        new PostingEntry(Account.VENUE, Side.CREDIT, LedgerAsset.ETH, new BigDecimal("8.1152766")),
        new PostingEntry(Account.VENUE, Side.DEBIT, LedgerAsset.BTC, new BigDecimal("0.49")),
        new PostingEntry(Account.OWED_TO_GUESTS, Side.CREDIT, LedgerAsset.BTC, new BigDecimal("0.49")),
        new PostingEntry(Account.VENUE_FEES, Side.DEBIT, LedgerAsset.BTC, new BigDecimal("0.0005")),
        new PostingEntry(Account.VENUE, Side.CREDIT, LedgerAsset.BTC, new BigDecimal("0.0005")),
        new PostingEntry(Account.OWED_TO_GUESTS, Side.DEBIT, LedgerAsset.ETH, new BigDecimal("0.0000001")),
        new PostingEntry(Account.MARGIN, Side.CREDIT, LedgerAsset.ETH, new BigDecimal("0.0000001")),
        new PostingEntry(Account.OWED_TO_GUESTS, Side.DEBIT, LedgerAsset.ETH, new BigDecimal("0.0081234")),
        new PostingEntry(Account.VENUE_FEES, Side.CREDIT, LedgerAsset.ETH, new BigDecimal("0.0081234"))))
      .build());
  }

  @Test
  void shouldLeaveTheWithheldFeesOutOfALaterSellBacksPosting() {
    // given
    var event = new SellBackPostingRequested(SOME_EXCHANGE_ID, "sell-back-posting", 3,
      new CryptoAmount(new BigDecimal("3"), Asset.ETH), new CryptoAmount(new BigDecimal("0.19"), Asset.BTC),
      new CryptoAmount(new BigDecimal("0.0002"), Asset.BTC), new CryptoAmount(BigDecimal.ZERO, Asset.ETH),
      new CryptoAmount(BigDecimal.ZERO, Asset.ETH));

    // when
    var actual = MAPPER.toPostingRequest(event);

    // then
    assertThat(actual.entries()).extracting(PostingEntry::account).containsExactly(Account.OWED_TO_GUESTS,
      Account.VENUE, Account.VENUE, Account.OWED_TO_GUESTS, Account.VENUE_FEES, Account.VENUE);
  }

  @Test
  void shouldPostAReturnsSurplusToMargin() {
    // when
    var actual = MAPPER.toPostingRequest(new VenueReturnSurplusPostingRequested(SOME_EXCHANGE_ID, "surplus",
      new CryptoAmount(new BigDecimal("0.01"), Asset.BTC)));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(PostingRequestedEvent.builder()
      .exchangeId(SOME_EXCHANGE_ID)
      .reference("surplus")
      .description("Surplus of a converted deposit's sell-back")
      .entries(List.of(
        new PostingEntry(Account.OWED_TO_GUESTS, Side.DEBIT, LedgerAsset.BTC, new BigDecimal("0.01")),
        new PostingEntry(Account.MARGIN, Side.CREDIT, LedgerAsset.BTC, new BigDecimal("0.01"))))
      .build());
  }

  @Test
  void shouldMapAReturnsPostingToItsThreeLegs() {
    // when
    var actual = MAPPER.toPostingRequest(new VenueReturnPostingRequested(SOME_EXCHANGE_ID,
      venueReturnPostingReference(SOME_EXCHANGE_ID), SOME_RETURNED, SOME_RETURN_FEE,
      SOME_RETURN_LEFTOVER));

    // then
    assertThat(actual.entries()).extracting(PostingEntry::account, PostingEntry::side, PostingEntry::amount)
      .containsExactly(
        tuple(Account.OWED_TO_GUESTS, Side.DEBIT, new BigDecimal("0.49998")),
        tuple(Account.VENUE, Side.CREDIT, new BigDecimal("0.49998")),
        tuple(Account.NETWORK_FEES, Side.DEBIT, new BigDecimal("0.00002")),
        tuple(Account.VENUE, Side.CREDIT, new BigDecimal("0.00002")),
        tuple(Account.OWED_TO_GUESTS, Side.DEBIT, new BigDecimal("0.00002")),
        tuple(Account.NETWORK_FEES, Side.CREDIT, new BigDecimal("0.00002")));
  }

  @Test
  void shouldPostWhatTheReturnLeftAtTheVenueAsMargin() {
    // when
    var actual = MAPPER.toPostingRequest(new VenueReturnPostingRequested(SOME_EXCHANGE_ID,
      venueReturnPostingReference(SOME_EXCHANGE_ID), SOME_RETURNED, SOME_RETURN_FEE,
      new CryptoAmount(new BigDecimal("0.00000001"), com.cryptoswap.exchange.domain.common.model.Asset.BTC)));

    // then
    assertThat(actual.entries().subList(6, 8)).extracting(PostingEntry::account, PostingEntry::side,
      PostingEntry::amount).containsExactly(
        tuple(Account.OWED_TO_GUESTS, Side.DEBIT, new BigDecimal("0.00000001")),
        tuple(Account.MARGIN, Side.CREDIT, new BigDecimal("0.00000001")));
  }

  @Nested
  class WriteOffTests {

    private static final com.cryptoswap.ledger.api.model.Asset LEDGER_BTC = com.cryptoswap.ledger.api.model.Asset.BTC;
    private static final List<PostingEntry> ENTRIES = List.of(
      new PostingEntry(Account.LOSSES, Side.DEBIT, LEDGER_BTC, new BigDecimal("0.01")),
      new PostingEntry(Account.CUSTODY, Side.CREDIT, LEDGER_BTC, new BigDecimal("0.01")));

    @Test
    void shouldMapAnApprovedWriteOffToAPostingDebitingLossesForItsExchange() {
      // given
      var pending = pendingWriteOff();
      var event = (WriteOffPostingRequested) Objects.requireNonNull(
        pending.ordered(APPROVAL, SOME_ACTION_CLOCK).event());
      var expected = PostingRequestedEvent.builder()
        .exchangeId(SOME_EXCHANGE_ID)
        .reference(pending.publicId() + ":WRITE_OFF_POSTING_TRIGGERED")
        .description(WRITE_OFF_REASON)
        .entries(ENTRIES)
        .build();

      // when
      var actual = MAPPER.toPostingRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldMapAWriteOffOfADepositNoExchangeHoldsToAPostingUnderItsAddress() {
      // given
      var pending = pendingWriteOffOfADepositNoExchangeHolds();
      var event = (WriteOffPostingRequested) Objects.requireNonNull(
        pending.ordered(APPROVAL, SOME_ACTION_CLOCK).event());
      var expected = PostingRequestedEvent.builder()
        .depositAddress(WRITE_OFF_DEPOSIT_ADDRESS)
        .reference(pending.publicId() + ":WRITE_OFF_POSTING_TRIGGERED")
        .description(WRITE_OFF_REASON)
        .entries(ENTRIES)
        .build();

      // when
      var actual = MAPPER.toPostingRequest(event);

      // then
      assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }
  }
}
