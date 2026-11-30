package com.cryptoswap.custody.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CryptoAmountTest {

  @ParameterizedTest
  @CsvSource({"BTC, 0.00000001", "ETH, 0.000000000000000001", "USDT_ERC20, 0.000001", "USDC_ERC20, 1.100000"})
  void shouldAcceptAsManyDecimalsAsTheAssetHas(Asset asset, String value) {
    // when
    var amount = CryptoAmount.of(value, asset);

    // then
    assertThat(amount).isEqualTo(new CryptoAmount(new BigDecimal(value), asset));
  }

  @ParameterizedTest
  @CsvSource({"BTC, 0.000000001", "ETH, 0.0000000000000000001", "USDT_ERC20, 0.0000001", "USDC_ERC20, 1.0000001"})
  void shouldRefuseMoreDecimalsThanTheAssetHas(Asset asset, String value) {
    // when / then
    assertThatThrownBy(() -> CryptoAmount.of(value, asset))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("%s has %d decimal places; %s has more".formatted(asset, asset.decimals(), value));
  }

  @Test
  void shouldAddAmountsOfOneAsset() {
    // when
    var sum = CryptoAmount.of("1.5", Asset.ETH).plus(CryptoAmount.of("0.25", Asset.ETH));

    // then
    assertThat(sum).isEqualTo(CryptoAmount.of("1.75", Asset.ETH));
  }

  @Test
  void shouldSubtractAmountsOfOneAsset() {
    // when
    var difference = CryptoAmount.of("1.5", Asset.BTC).minus(CryptoAmount.of("0.25", Asset.BTC));

    // then
    assertThat(difference).isEqualTo(CryptoAmount.of("1.25", Asset.BTC));
  }

  @Test
  void shouldCompareAmountsOfOneAsset() {
    // given
    var larger = CryptoAmount.of("2", Asset.USDT_ERC20);
    var smaller = CryptoAmount.of("1", Asset.USDT_ERC20);

    // when / then
    assertThat(larger.isGreaterThan(smaller)).isTrue();
    assertThat(smaller.isGreaterThan(larger)).isFalse();
    assertThat(larger.isGreaterThan(larger)).isFalse();
  }

  @Test
  void shouldRefuseAddingAcrossAssets() {
    // given
    var eth = CryptoAmount.of("1", Asset.ETH);
    var btc = CryptoAmount.of("1", Asset.BTC);

    // when / then
    assertThatThrownBy(() -> eth.plus(btc))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot combine ETH with BTC");
  }

  @Test
  void shouldRefuseSubtractingAcrossAssets() {
    // given
    var usdt = CryptoAmount.of("1", Asset.USDT_ERC20);
    var usdc = CryptoAmount.of("1", Asset.USDC_ERC20);

    // when / then
    assertThatThrownBy(() -> usdt.minus(usdc))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot combine USDT_ERC20 with USDC_ERC20");
  }

  @Test
  void shouldRefuseComparingAcrossAssets() {
    // given
    var usdt = CryptoAmount.of("1", Asset.USDT_ERC20);
    var usdc = CryptoAmount.of("1", Asset.USDC_ERC20);

    // when / then
    assertThatThrownBy(() -> usdt.isGreaterThan(usdc)).isInstanceOf(IllegalArgumentException.class);
  }
}
