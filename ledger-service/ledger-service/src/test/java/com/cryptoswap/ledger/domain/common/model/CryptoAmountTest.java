package com.cryptoswap.ledger.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CryptoAmountTest {

  @ParameterizedTest
  @CsvSource({
    "1.000001, USDT",
    "1.00000000, BTC",
    "0.000000000000000001, ETH",
    "1E+3, USDC",
    "1.0000000000, USDC"})
  void shouldAcceptAnAmountWithinTheDecimalsOfItsAsset(BigDecimal value, Asset asset) {
    // when
    var actual = new CryptoAmount(value, asset);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new CryptoAmount(value, asset));
  }

  @ParameterizedTest
  @CsvSource({
    "1.0000001, USDT",
    "0.000000001, BTC",
    "0.0000000000000000001, ETH"})
  void shouldRefuseMoreDecimalPlacesThanItsAssetHas(BigDecimal value, Asset asset) {
    // when / then
    assertThatThrownBy(() -> new CryptoAmount(value, asset))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("%s has %d decimals, got %s".formatted(asset, asset.decimals(), value.toPlainString()));
  }

  @Test
  void shouldRefuseANullValue() {
    // when / then
    assertThatThrownBy(() -> new CryptoAmount(null, Asset.ETH))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("value");
  }

  @Test
  void shouldRefuseANullAsset() {
    // when / then
    assertThatThrownBy(() -> new CryptoAmount(BigDecimal.ONE, null))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("asset");
  }

  @Test
  void shouldAddAmountsOfTheSameAsset() {
    // given
    var left = new CryptoAmount(new BigDecimal("0.5"), Asset.ETH);
    var right = new CryptoAmount(new BigDecimal("0.25"), Asset.ETH);

    // when
    var actual = left.add(right);

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new CryptoAmount(new BigDecimal("0.75"), Asset.ETH));
  }

  @Test
  void shouldRefuseToAddAmountsOfDifferentAssets() {
    // given
    var usdt = new CryptoAmount(BigDecimal.ONE, Asset.USDT);
    var usdc = new CryptoAmount(BigDecimal.ONE, Asset.USDC);

    // when / then
    assertThatThrownBy(() -> usdt.add(usdc))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot add USDT and USDC");
  }

  @Test
  void shouldSubtractAmountsOfTheSameAsset() {
    // given
    var left = new CryptoAmount(BigDecimal.ONE, Asset.BTC);
    var right = new CryptoAmount(new BigDecimal("0.25"), Asset.BTC);

    // when
    var actual = left.subtract(right);

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new CryptoAmount(new BigDecimal("0.75"), Asset.BTC));
  }

  @Test
  void shouldRefuseToSubtractAmountsOfDifferentAssets() {
    // given
    var btc = new CryptoAmount(BigDecimal.ONE, Asset.BTC);
    var eth = new CryptoAmount(BigDecimal.ONE, Asset.ETH);

    // when / then
    assertThatThrownBy(() -> btc.subtract(eth))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot subtract BTC and ETH");
  }

  @Test
  void shouldNegateAnAmount() {
    // given
    var amount = new CryptoAmount(new BigDecimal("0.5"), Asset.ETH);

    // when
    var actual = amount.negate();

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new CryptoAmount(new BigDecimal("-0.5"), Asset.ETH));
  }

  @ParameterizedTest
  @CsvSource({"1, true, false", "0.00000001, true, false", "0, false, true", "0.000, false, true",
    "-0.1, false, false"})
  void shouldTellASignFromTheValue(BigDecimal value, boolean positive, boolean zero) {
    // given
    var amount = new CryptoAmount(value, Asset.BTC);

    // when
    var actual = List.of(amount.isPositive(), amount.isZero());

    // then
    assertThat(actual).containsExactly(positive, zero);
  }

  @Test
  void shouldStartFromZero() {
    // when
    var actual = CryptoAmount.zero(Asset.USDC);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(new CryptoAmount(BigDecimal.ZERO, Asset.USDC));
  }

  @ParameterizedTest
  @CsvSource({"0.5, BTC, 0.50000000", "-2, USDT, -2.000000", "0.500000000000000000, BTC, 0.50000000",
    "0, ETH, 0.000000000000000000"})
  void shouldWriteAnAmountWithItsAssetsDecimals(BigDecimal value, Asset asset, String expected) {
    // when
    var actual = new CryptoAmount(value, asset).toAssetScale();

    // then
    assertThat(actual.value().toPlainString()).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"1.00000000, BTC, true", "1.000000001, BTC, false", "1.0000000000, USDC, true", "1.0000001, USDC, false"})
  void shouldTellWhetherAValueFitsTheDecimalsOfAnAsset(BigDecimal value, Asset asset, boolean expected) {
    // when
    var actual = CryptoAmount.fitsDecimals(value, asset);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
