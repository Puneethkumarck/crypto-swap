package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.COMPLETED_HOLDING_MOVE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_MOVED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.FAILED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_BINANCE_WITHDRAWAL_ID;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAID_OUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FAILURE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_FEE;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_REFERENCE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEPT_AMOUNT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ExchangeTransferTest {

  @Test
  void shouldShowARequestedSweepWithNothingReported() {
    // given
    var sweep = SweepTransfer.requested(SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS);

    // when
    var actual = ExchangeTransfer.of(sweep);

    // then
    assertThat(actual).isEqualTo(new ExchangeTransfer(TransferKind.SWEEP, SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT,
      null, SOME_FUNDING_ADDRESS, TransferState.REQUESTED, null, null, null, null, null));
  }

  @Test
  void shouldShowACompletedSweepWithItsHashAndFee() {
    // given
    var sweep = SweepTransfer.requested(SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT, SOME_FUNDING_ADDRESS)
      .settled(COMPLETED_SWEEP);

    // when
    var actual = ExchangeTransfer.of(sweep);

    // then
    assertThat(actual).isEqualTo(new ExchangeTransfer(TransferKind.SWEEP, SOME_SWEEP_REFERENCE, SOME_SWEPT_AMOUNT,
      null, SOME_FUNDING_ADDRESS, TransferState.COMPLETED, SOME_SWEEP_HASH, SOME_SWEEP_FEE, null, null, null));
  }

  @Test
  void shouldShowACompletedPayoutWithWhatTheGuestReceived() {
    // given
    var payout = PayoutTransfer.requested(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS)
      .settled(COMPLETED_PAYOUT);

    // when
    var actual = ExchangeTransfer.of(payout);

    // then
    assertThat(actual).isEqualTo(new ExchangeTransfer(TransferKind.PAYOUT, SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT,
      null, SOME_RECIPIENT_ADDRESS, TransferState.COMPLETED, SOME_PAYOUT_HASH, SOME_PAYOUT_FEE,
      SOME_BINANCE_WITHDRAWAL_ID, SOME_PAID_OUT, null));
  }

  @Test
  void shouldShowAFailedPayoutWithItsReason() {
    // given
    var payout = PayoutTransfer.requested(SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT, SOME_RECIPIENT_ADDRESS)
      .settled(FAILED_PAYOUT);

    // when
    var actual = ExchangeTransfer.of(payout);

    // then
    assertThat(actual).isEqualTo(new ExchangeTransfer(TransferKind.PAYOUT, SOME_PAYOUT_REFERENCE, SOME_PAYOUT_AMOUNT,
      null, SOME_RECIPIENT_ADDRESS, TransferState.FAILED, null, null, null, null, SOME_PAYOUT_FAILURE));
  }

  @Test
  void shouldShowAMoveToTheHoldingWalletWithNoDestination() {
    // given
    var move = HoldingMove.requested(SOME_HOLDING_MOVE_REFERENCE, SOME_MOVED_AMOUNT, SOME_REFUND_FEE_ESTIMATE)
      .settled(COMPLETED_HOLDING_MOVE);

    // when
    var actual = ExchangeTransfer.of(move);

    // then
    assertThat(actual).isEqualTo(new ExchangeTransfer(TransferKind.HOLDING_MOVE, SOME_HOLDING_MOVE_REFERENCE,
      SOME_MOVED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, null, TransferState.COMPLETED, SOME_HOLDING_MOVE_HASH,
      SOME_HOLDING_MOVE_NETWORK_FEE, null, null, null));
  }

  @Test
  void shouldShowARefundWithWhatWasWithheld() {
    // given
    var refund = RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_ADDRESS).settled(COMPLETED_REFUND);

    // when
    var actual = ExchangeTransfer.of(refund, false);

    // then
    assertThat(actual).isEqualTo(new ExchangeTransfer(TransferKind.REFUND, SOME_REFUND_REFERENCE,
      SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE, null, null, null));
  }

  @Test
  void shouldShowARefundFromTheHoldingWalletAsItsOwnKind() {
    // given
    var refund = RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_ADDRESS);

    // when
    var actual = ExchangeTransfer.of(refund, true);

    // then
    assertThat(actual).isEqualTo(new ExchangeTransfer(TransferKind.REFUND_FROM_HOLDING, SOME_REFUND_REFERENCE,
      SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.REQUESTED, null, null, null,
      null, null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.1"})
  void shouldRefuseAnAmountThatIsNotPositive(String amount) {
    // given
    var notPositive = new CryptoAmount(new BigDecimal(amount), Asset.BTC);

    // when / then
    assertThatThrownBy(() -> new ExchangeTransfer(TransferKind.SWEEP, SOME_SWEEP_REFERENCE, notPositive, null,
      SOME_FUNDING_ADDRESS, TransferState.REQUESTED, null, null, null, null, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer has a positive amount, got " + notPositive);
  }

  @Test
  void shouldRefuseAWithheldAmountInAnotherAsset() {
    // given
    var inEth = new CryptoAmount(new BigDecimal("0.001"), Asset.ETH);

    // when / then
    assertThatThrownBy(() -> new ExchangeTransfer(TransferKind.REFUND, SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT,
      inEth, SOME_REFUND_ADDRESS, TransferState.REQUESTED, null, null, null, null, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer withholds in BTC, got " + inEth);
  }
}
