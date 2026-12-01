package com.cryptoswap.exchange.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CryptoAmountTest {

  @Test
  void shouldBeEqualWhateverTheTrailingZeros() {
    // given
    var expected = new CryptoAmount(new BigDecimal("0.5"), Asset.BTC);

    // when
    var actual = new CryptoAmount(new BigDecimal("0.500000000000"), Asset.BTC);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseMoreDecimalsThanItsAsset() {
    // when / then
    assertThatThrownBy(() -> new CryptoAmount(new BigDecimal("1.0000001"), Asset.USDT))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("USDT has 6 decimals, got 1.0000001");
  }

  @Test
  void shouldAcceptAsManyDecimalsAsItsAsset() {
    // when
    var actual = new CryptoAmount(new BigDecimal("1.000001"), Asset.USDT);

    // then
    assertThat(actual.toPlainString()).isEqualTo("1.000001");
  }

  @Test
  void shouldRoundUpAndDownToItsAssetsDecimals() {
    // given
    var value = new BigDecimal("0.000000011");

    // when
    var up = CryptoAmount.roundedUp(value, Asset.BTC);
    var down = CryptoAmount.roundedDown(value, Asset.BTC);

    // then
    assertThat(up).isEqualTo(new CryptoAmount(new BigDecimal("0.00000002"), Asset.BTC));
    assertThat(down).isEqualTo(new CryptoAmount(new BigDecimal("0.00000001"), Asset.BTC));
  }

  @Test
  void shouldCompareAmountsOfOneAsset() {
    // given
    var small = new CryptoAmount(new BigDecimal("1"), Asset.ETH);
    var large = new CryptoAmount(new BigDecimal("2"), Asset.ETH);

    // then
    assertThat(small.isLessThan(large)).isTrue();
    assertThat(large.isLessThan(small)).isFalse();
    assertThat(small.isLessThan(small)).isFalse();
    assertThat(large.isGreaterThan(small)).isTrue();
    assertThat(small.isGreaterThan(large)).isFalse();
    assertThat(small.isGreaterThan(small)).isFalse();
    assertThat(small.max(large)).isEqualTo(large);
    assertThat(large.max(small)).isEqualTo(large);
  }

  @Test
  void shouldRefuseToCompareTwoAssets() {
    // given
    var btc = new CryptoAmount(BigDecimal.ONE, Asset.BTC);
    var eth = new CryptoAmount(BigDecimal.ONE, Asset.ETH);

    // when / then
    assertThatThrownBy(() -> btc.isLessThan(eth))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot compare BTC with ETH");
  }

  @Test
  void shouldTellAPositiveAmount() {
    // then
    assertThat(new CryptoAmount(new BigDecimal("0.00000001"), Asset.BTC).isPositive()).isTrue();
    assertThat(new CryptoAmount(BigDecimal.ZERO, Asset.BTC).isPositive()).isFalse();
    assertThat(new CryptoAmount(new BigDecimal("-1"), Asset.BTC).isPositive()).isFalse();
  }

  @Test
  void shouldWriteItsValueWithoutAnExponent() {
    // when
    var actual = new CryptoAmount(new BigDecimal("6000.00"), Asset.USDT);

    // then
    assertThat(actual.toPlainString()).isEqualTo("6000");
    assertThat(actual).hasToString("6000 USDT");
  }
}
