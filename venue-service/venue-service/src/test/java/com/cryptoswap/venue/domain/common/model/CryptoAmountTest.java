package com.cryptoswap.venue.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CryptoAmountTest {

  @Test
  void shouldAcceptAsManyDecimalsAsTheAssetHas() {
    // when
    var amount = new CryptoAmount(new BigDecimal("0.00000001"), Asset.BTC);

    // then
    assertThat(amount).usingRecursiveComparison()
      .isEqualTo(new CryptoAmount(new BigDecimal("1E-8"), Asset.BTC));
  }

  @Test
  void shouldDropTrailingZerosBeyondTheAssetDecimals() {
    // when
    var amount = new CryptoAmount(new BigDecimal("1.500000000"), Asset.USDT);

    // then
    assertThat(amount.value()).isEqualTo(new BigDecimal("1.5"));
  }

  @Test
  void shouldBeEqualWhateverScaleTheValueIsWrittenWith() {
    // given
    var written = new CryptoAmount(new BigDecimal("1.50"), Asset.USDT);

    // when
    var equal = written.equals(new CryptoAmount(new BigDecimal("1.5"), Asset.USDT));

    // then
    assertThat(equal).isTrue();
    assertThat(written).hasSameHashCodeAs(new CryptoAmount(new BigDecimal("1.5"), Asset.USDT));
  }

  @Test
  void shouldRefuseMoreDecimalsThanTheAssetHas() {
    // when / then
    assertThatThrownBy(() -> new CryptoAmount(new BigDecimal("0.0000001"), Asset.USDC))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("USDC has 6 decimals, got 0.0000001");
  }

  @Test
  void shouldRoundUpToTheAssetDecimals() {
    // when
    var amount = CryptoAmount.roundedUp(new BigDecimal("0.0000000101"), Asset.BTC);

    // then
    assertThat(amount).isEqualTo(new CryptoAmount(new BigDecimal("0.00000002"), Asset.BTC));
  }

  @Test
  void shouldRoundDownToTheAssetDecimals() {
    // when
    var amount = CryptoAmount.roundedDown(new BigDecimal("1.9999999"), Asset.USDT);

    // then
    assertThat(amount).isEqualTo(new CryptoAmount(new BigDecimal("1.999999"), Asset.USDT));
  }

  @Test
  void shouldKeepAnAmountRoundedUpThatNeedsNoRounding() {
    // when
    var amount = CryptoAmount.roundedUp(new BigDecimal("2.5"), Asset.ETH);

    // then
    assertThat(amount).isEqualTo(new CryptoAmount(new BigDecimal("2.5"), Asset.ETH));
  }

  @Test
  void shouldKeepAnAmountRoundedDownThatNeedsNoRounding() {
    // when
    var amount = CryptoAmount.roundedDown(new BigDecimal("2.5"), Asset.ETH);

    // then
    assertThat(amount).isEqualTo(new CryptoAmount(new BigDecimal("2.5"), Asset.ETH));
  }

  @ParameterizedTest
  @CsvSource({"1, 2, true", "2, 1, false", "1, 1, false"})
  void shouldCompareAmountsOfTheSameAsset(String left, String right, boolean expected) {
    // given
    var amount = new CryptoAmount(new BigDecimal(left), Asset.ETH);

    // when
    var lessThan = amount.isLessThan(new CryptoAmount(new BigDecimal(right), Asset.ETH));

    // then
    assertThat(lessThan).isEqualTo(expected);
  }

  @Test
  void shouldRefuseToCompareAmountsOfDifferentAssets() {
    // given
    var eth = new CryptoAmount(BigDecimal.ONE, Asset.ETH);
    var btc = new CryptoAmount(BigDecimal.ONE, Asset.BTC);

    // when / then
    assertThatThrownBy(() -> eth.isLessThan(btc))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot compare BTC with ETH");
  }

  @ParameterizedTest
  @CsvSource({"0.1, true", "0, false", "-0.1, false"})
  void shouldTellWhetherAnAmountIsPositive(String value, boolean expected) {
    // given
    var amount = new CryptoAmount(new BigDecimal(value), Asset.ETH);

    // when
    var positive = amount.isPositive();

    // then
    assertThat(positive).isEqualTo(expected);
  }

  @Test
  void shouldSubtractAnAmountOfTheSameAsset() {
    // when
    var difference = CryptoAmount.difference(new CryptoAmount(new BigDecimal("2"), Asset.ETH),
      new CryptoAmount(new BigDecimal("1.2"), Asset.ETH));

    // then
    assertThat(difference).isEqualTo(new CryptoAmount(new BigDecimal("0.8"), Asset.ETH));
  }

  @Test
  void shouldRefuseToSubtractAnotherAsset() {
    // given
    var eth = new CryptoAmount(BigDecimal.ONE, Asset.ETH);
    var btc = new CryptoAmount(BigDecimal.ONE, Asset.BTC);

    // when / then
    assertThatThrownBy(() -> CryptoAmount.difference(eth, btc))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot subtract BTC from ETH");
  }
}
