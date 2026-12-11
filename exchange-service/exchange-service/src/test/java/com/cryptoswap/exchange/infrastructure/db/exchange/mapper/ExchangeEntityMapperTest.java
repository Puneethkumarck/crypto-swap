package com.cryptoswap.exchange.infrastructure.db.exchange.mapper;

import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMove;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTransfer;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTransfer;
import com.cryptoswap.exchange.infrastructure.db.exchange.HoldingMoveJson;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmedExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.confirmingExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withPostedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withRefundedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withWaitingCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.searchViewRowOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.summaryOf;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.operatorRefundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepingExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweptExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FAILED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FIRST_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SECOND_ORDER_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_BINANCE_ORDER_ID;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.secondOrderingExchange;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.settled;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderState;
import com.cryptoswap.exchange.infrastructure.db.exchange.DepositJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.PayoutJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.RefundJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.SweepJson;
import com.cryptoswap.exchange.infrastructure.db.exchange.VenueOrderJson;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ExchangeEntityMapperTest {

  private final ExchangeEntityMapper mapper = Mappers.getMapper(ExchangeEntityMapper.class);

  @Test
  void shouldReadBackTheExchangeItWrote() {
    // given
    var exchange = createdExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldReadBackAPostedExtraDepositWithItsSteps() {
    // given
    var exchange = withPostedExtraDeposit(createdExchange());

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldReadBackACooldownDepositAndTheRestartedCooldown() {
    // given
    var exchange = withRefundedCooldownDeposit(finishedCoolingExchange(), SOME_COOLDOWN_END_CLOCK);

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
    assertThat(mapper.toEntity(exchange).getOpenExtraDeposits()).isZero();
  }

  @Test
  void shouldReadBackACooldownDepositInTheHoldingWallet() {
    // given
    var exchange = withMovedCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldCountACooldownDepositWaitingForAnAddressAsRefundPending() {
    // given
    var exchange = withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());

    // when
    var actual = mapper.toEntity(exchange).getRefundPendingExtraDeposits();

    // then
    assertThat(actual).isEqualTo(1);
  }

  @Test
  void shouldReadBackAConfirmingExtraDepositAsStillOpen() {
    // given
    var exchange = withConfirmingExtraDeposit(createdExchange());

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldListASearchRowWithItsDepositsTransactionHash() {
    // given
    var exchange = confirmedExchange();

    // when
    var actual = mapper.toSummary(searchViewRowOf(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(summaryOf(exchange));
  }

  @Test
  void shouldListASearchRowWithNoDeposit() {
    // given
    var exchange = createdExchange();

    // when
    var actual = mapper.toSummary(searchViewRowOf(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(summaryOf(exchange));
  }

  @Test
  void shouldReadBackTheDepositItWrote() {
    // given
    var exchange = confirmedExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldStoreTheDepositAsOneJsonValueWithTheAmountAsText() {
    // given
    var expected = new DepositJson(SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, "0.5", Asset.BTC, 1, 2);

    // when
    var actual = mapper.toEntity(confirmingExchange()).getDeposit();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReadNoDepositAsNoDeposit() {
    // given
    var entity = mapper.toEntity(createdExchange());

    // when
    var actual = mapper.toDomain(entity).deposit();

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldReadBackARequestedSweepItWrote() {
    // given
    var exchange = sweepingExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldReadBackACompletedSweepWithItsHashAndFee() {
    // given
    var exchange = sweptExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldStoreTheSweepAsOneJsonValueWithItsAmountsAsText() {
    // given
    var expected = new SweepJson(SOME_SWEEP_REFERENCE, 1, "0.5", Asset.BTC, SOME_FUNDING_ADDRESS,
      TransferState.COMPLETED, SOME_SWEEP_HASH, "0.0001", Asset.BTC);

    // when
    var actual = mapper.toEntity(sweptExchange()).getSweep();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReadBackEachVenueOrderItWrote() {
    // given
    var exchange = settled(secondOrderingExchange(), 2, FAILED_ORDER);

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldStoreTheVenueOrdersAsOneJsonArrayWithTheirAmountsAsText() {
    // given
    var expected = List.of(new VenueOrderJson(1, FIRST_ORDER_REFERENCE, "0.5", Asset.BTC, Asset.ETH,
      VenueOrderState.COMPLETED, SOME_BINANCE_ORDER_ID, "0.3", "0.2", "0.19", "4.8", "0.0048", null),
      new VenueOrderJson(2, SECOND_ORDER_REFERENCE, "0.19", Asset.BTC, Asset.ETH, VenueOrderState.REQUESTED, null,
        null, null, null, null, null, null));

    // when
    var actual = mapper.toEntity(secondOrderingExchange()).getVenueOrders();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReadNoVenueOrdersAsNone() {
    // given
    var entity = mapper.toEntity(sweptExchange());
    entity.setVenueOrders(null);

    // when
    var actual = mapper.toDomain(entity).venueOrders();

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldReadBackTheRefundAndItsReasonItWrote() {
    // given
    var exchange = refundPostedExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldReadBackTheRefundAddressGivenInRefundPendingAndItsKey() {
    // given
    var exchange = refundAddressGivenExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldReadBackTheOperatorsRefundAddressOrders() {
    // given
    var exchange = operatorRefundAddressGivenExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldStoreNoOperatorOrdersAsNull() {
    // when
    var actual = mapper.toEntity(refundAddressGivenExchange());

    // then
    assertThat(actual.getRefundAddressOrders()).isNull();
  }

  @Test
  void shouldStoreTheCompletedRefundWithItsAmountsAsText() {
    // given
    var expected = new RefundJson(SOME_REFUND_REFERENCE, 1, "0.4999", "0.0001", Asset.BTC, SOME_REFUND_ADDRESS,
      TransferState.COMPLETED, SOME_REFUND_HASH, "0.00009", Asset.BTC);

    // when
    var actual = mapper.toEntity(refundedExchange()).getRefund();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldReadAReasonWithNoRefundTransfer() {
    // given
    var exchange = refundAddressMissingExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldReadBackThePayoutItWrote() {
    // given
    var exchange = payoutPostedExchange();

    // when
    var actual = mapper.toDomain(mapper.toEntity(exchange));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(exchange);
  }

  @Test
  void shouldStoreTheCompletedPayoutWithItsAmountsAsText() {
    // given
    var expected = new PayoutJson(SOME_PAYOUT_REFERENCE, 1, "8.07470021", Asset.ETH, SOME_RECIPIENT_ADDRESS,
      TransferState.COMPLETED, SOME_BINANCE_WITHDRAWAL_ID, SOME_PAYOUT_HASH, "0.0004", "8.07430021", null);

    // when
    var actual = mapper.toEntity(paidOutExchange()).getPayout();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldStoreARequestedPayoutWithNothingReported() {
    // given
    var expected = new PayoutJson(SOME_PAYOUT_REFERENCE, 1, "8.07470021", Asset.ETH, SOME_RECIPIENT_ADDRESS,
      TransferState.REQUESTED, null, null, null, null, null);

    // when
    var actual = mapper.toEntity(payingOutExchange()).getPayout();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldStoreNoPayoutBeforeItIsRequested() {
    // when
    var actual = mapper.toEntity(sweptExchange()).getPayout();

    // then
    assertThat(actual).isNull();
  }

  @Test
  void shouldStoreNoFeeWhenNoneWasReported() {
    // given
    var expected = new SweepJson(SOME_SWEEP_REFERENCE, 1, "0.5", Asset.BTC, SOME_FUNDING_ADDRESS,
      TransferState.REQUESTED, null, null, null);

    // when
    var actual = mapper.toEntity(sweepingExchange()).getSweep();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldStoreTheCurrentStageBesideTheHistory() {
    // when
    var actual = mapper.toEntity(createdExchange()).getStage();

    // then
    assertThat(actual).isEqualTo(Exchange.Stage.AWAITING_DEPOSIT);
  }

  @Test
  void shouldReadBackTheCreationRequestItWrote() {
    // when
    var actual = mapper.toDomain(mapper.toEntity(SOME_CREATION_REQUEST));

    // then
    assertThat(actual).isEqualTo(SOME_CREATION_REQUEST);
  }

  @Test
  void shouldGiveACreationRequestRowATimeOrderedId() {
    // when
    var actual = mapper.toEntity(SOME_CREATION_REQUEST).getId();

    // then
    assertThat(actual).isNotNull().extracting(UUID::version).isEqualTo(7);
  }

  @Test
  void shouldReadASweepStoredWithoutAnAttemptAsTheFirst() {
    // given
    var json = new SweepJson(SOME_SWEEP_REFERENCE, null, "0.5", Asset.BTC, SOME_FUNDING_ADDRESS,
      TransferState.REQUESTED, null, null, null);

    // when
    var actual = mapper.toSweep(json);

    // then
    assertThat(actual).isEqualTo(SweepTransfer.requested(SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT,
      SOME_FUNDING_ADDRESS));
  }

  @Test
  void shouldReadARefundStoredWithoutAnAttemptAsTheFirst() {
    // given
    var json = new RefundJson(SOME_REFUND_REFERENCE, null, "0.4999", "0.0001", Asset.BTC, SOME_REFUND_ADDRESS,
      TransferState.REQUESTED, null, null, null);

    // when
    var actual = mapper.toRefund(json);

    // then
    assertThat(actual).isEqualTo(RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS));
  }

  @Test
  void shouldReadAMoveStoredWithoutAnAttemptAsTheFirst() {
    // given
    var json = new HoldingMoveJson(SOME_HOLDING_MOVE_REFERENCE, null, "0.4999", "0.0001", Asset.BTC,
      TransferState.REQUESTED, null, null, null);

    // when
    var actual = mapper.toHoldingMove(json);

    // then
    assertThat(actual).isEqualTo(HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE));
  }

  @Test
  void shouldStoreTheAttemptOfANumberedSweep() {
    // given
    var sweep = SweepTransfer.requested(SOME_SWEEP_REFERENCE + ":2", 2, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS);
    var expected = new SweepJson(SOME_SWEEP_REFERENCE + ":2", 2, "0.5", Asset.BTC, SOME_FUNDING_ADDRESS,
      TransferState.REQUESTED, null, null, null);

    // when
    var actual = mapper.toJson(sweep);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
