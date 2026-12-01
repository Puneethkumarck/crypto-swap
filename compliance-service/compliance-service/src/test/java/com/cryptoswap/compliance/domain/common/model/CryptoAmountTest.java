package com.cryptoswap.compliance.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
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
      .hasMessage("Cannot add USDC to USDT");
  }
}
