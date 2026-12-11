package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUNDED_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_NETWORK_FEE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REFERENCE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RefundTransferTest {

  @Test
  void shouldBeRequestedWithNothingReported() {
    // when
    var actual = RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_ADDRESS);

    // then
    assertThat(actual).isEqualTo(new RefundTransfer(SOME_REFUND_REFERENCE, 1, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.REQUESTED, null, null));
  }

  @Test
  void shouldKeepWhatCustodyServiceReportedForACompletedRefund() {
    // given
    var requested = RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_ADDRESS);

    // when
    var actual = requested.settled(COMPLETED_REFUND);

    // then
    assertThat(actual).isEqualTo(new RefundTransfer(SOME_REFUND_REFERENCE, 1, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.COMPLETED, SOME_REFUND_HASH,
      SOME_REFUND_NETWORK_FEE));
  }

  @Test
  void shouldRecordAFailedRefund() {
    // given
    var requested = RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_ADDRESS);

    // when
    var actual = requested.settled(new TransferResult(TransferOutcome.FAILED, null, null));

    // then
    assertThat(actual).isEqualTo(new RefundTransfer(SOME_REFUND_REFERENCE, 1, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.FAILED, null, null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.1"})
  void shouldRefuseAnAmountThatIsNotPositive(String amount) {
    // given
    var notPositive = new CryptoAmount(new BigDecimal(amount), Asset.BTC);

    // when / then
    assertThatThrownBy(() -> RefundTransfer.requested(SOME_REFUND_REFERENCE, notPositive, SOME_REFUND_FEE_ESTIMATE,
      SOME_REFUND_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A refund has a positive amount, got " + notPositive);
  }

  @Test
  void shouldRefuseAWithheldAmountInAnotherAsset() {
    // given
    var inEth = new CryptoAmount(new BigDecimal("0.001"), Asset.ETH);

    // when / then
    assertThatThrownBy(() -> RefundTransfer.requested(SOME_REFUND_REFERENCE, SOME_REFUNDED_AMOUNT, inEth,
      SOME_REFUND_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A refund withholds a non-negative amount in BTC, got " + inEth);
  }

  @Test
  void shouldRefuseACompletedRefundWithoutAHash() {
    // when / then
    assertThatThrownBy(() -> new RefundTransfer(SOME_REFUND_REFERENCE, 1, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS, TransferState.COMPLETED, null, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed refund has a transaction hash");
  }

  @Test
  void shouldRefuseAnAttemptBelowOne() {
    // when / then
    assertThatThrownBy(() -> RefundTransfer.requested(SOME_REFUND_REFERENCE, 0, SOME_REFUNDED_AMOUNT,
      SOME_REFUND_FEE_ESTIMATE, SOME_REFUND_ADDRESS))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A refund's attempt is 1 or more, got 0");
  }
}
