package com.cryptoswap.custody.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.BigInteger;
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
  @CsvSource({"BTC, 150000, 0.0015", "BTC, 2500000000, 25", "ETH, 500000000000000000, 0.5",
    "ETH, 1, 0.000000000000000001",
    "USDT_ERC20, 250000000, 250", "USDC_ERC20, 12500000, 12.5", "BTC, 0, 0"})
  void shouldCountBaseUnitsInTheAssetsDecimalsWithoutTrailingZeros(Asset asset, String baseUnits, String expected) {
    // when
    var amount = CryptoAmount.ofBaseUnits(new BigInteger(baseUnits), asset);

    // then
    assertThat(amount).isEqualTo(new CryptoAmount(new BigDecimal(expected), asset));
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
  void shouldRefuseAddingAcrossAssets() {
    // given
    var eth = CryptoAmount.of("1", Asset.ETH);
    var btc = CryptoAmount.of("1", Asset.BTC);

    // when / then
    assertThatThrownBy(() -> eth.plus(btc))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Cannot combine ETH with BTC");
  }
}
