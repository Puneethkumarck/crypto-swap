package com.cryptoswap.venue.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CryptoAmountTest {

  @Test
  void shouldAcceptAsManyDecimalsAsTheAssetHas() {
    // when
    var amount = new CryptoAmount(new BigDecimal("0.00000001"), Asset.BTC);

    // then
    assertThat(amount.value()).isEqualByComparingTo("0.00000001");
    assertThat(amount.asset()).isEqualTo(Asset.BTC);
  }

  @Test
  void shouldAcceptTrailingZerosBeyondTheAssetDecimals() {
    // when
    var amount = new CryptoAmount(new BigDecimal("1.500000000"), Asset.USDT);

    // then
    assertThat(amount.value()).isEqualByComparingTo("1.5");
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
  void shouldKeepAnAmountThatNeedsNoRounding() {
    // when
    var up = CryptoAmount.roundedUp(new BigDecimal("2.5"), Asset.ETH);
    var down = CryptoAmount.roundedDown(new BigDecimal("2.5"), Asset.ETH);

    // then
    assertThat(up.value()).isEqualByComparingTo("2.5");
    assertThat(down.value()).isEqualByComparingTo("2.5");
  }

  @Test
  void shouldCompareAmountsOfTheSameAsset() {
    // given
    var small = new CryptoAmount(new BigDecimal("1"), Asset.ETH);
    var large = new CryptoAmount(new BigDecimal("2"), Asset.ETH);

    // when / then
    assertThat(small.isLessThan(large)).isTrue();
    assertThat(large.isLessThan(small)).isFalse();
    assertThat(small.isLessThan(small)).isFalse();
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

  @Test
  void shouldTellWhetherAnAmountIsPositive() {
    // when / then
    assertThat(new CryptoAmount(new BigDecimal("0.1"), Asset.ETH).isPositive()).isTrue();
    assertThat(new CryptoAmount(BigDecimal.ZERO, Asset.ETH).isPositive()).isFalse();
  }
}
