package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_FEE;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TransferResultTest {

  @Test
  void shouldKeepACompletedTransferWithItsHashAndFee() {
    // when
    var actual = new TransferResult(TransferOutcome.COMPLETED, SOME_SWEEP_HASH, SOME_SWEEP_FEE);

    // then
    assertThat(actual.networkFee()).isEqualTo(SOME_SWEEP_FEE);
  }

  @Test
  void shouldTakeAFailedTransferWithNoHash() {
    // when
    var actual = new TransferResult(TransferOutcome.FAILED, null, null);

    // then
    assertThat(actual.transactionHash()).isNull();
  }

  @Test
  void shouldRefuseACompletedTransferWithoutAHash() {
    // when / then
    assertThatThrownBy(() -> new TransferResult(TransferOutcome.COMPLETED, null, SOME_SWEEP_FEE))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A completed transfer has a transaction hash");
  }

  @Test
  void shouldRefuseANegativeFee() {
    // given
    var negative = new CryptoAmount(new BigDecimal("-0.0001"), Asset.BTC);

    // when / then
    assertThatThrownBy(() -> new TransferResult(TransferOutcome.COMPLETED, SOME_SWEEP_HASH, negative))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A network fee is never negative, got " + negative);
  }
}
