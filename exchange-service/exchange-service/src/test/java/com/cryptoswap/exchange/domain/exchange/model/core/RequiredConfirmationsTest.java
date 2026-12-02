package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RequiredConfirmationsTest {

  @Test
  void shouldGiveEachAssetItsCount() {
    // given
    var required = new RequiredConfirmations(Map.of(Asset.BTC, 2, Asset.ETH, 12, Asset.USDT, 10, Asset.USDC, 11));

    // when
    var actual = required.of(Asset.USDT);

    // then
    assertThat(actual).isEqualTo(10);
  }

  @Test
  void shouldRefuseAMissingAsset() {
    // when / then
    assertThatThrownBy(() -> new RequiredConfirmations(Map.of(Asset.BTC, 2, Asset.ETH, 12, Asset.USDT, 12)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Required confirmations are missing for [USDC]");
  }

  @Test
  void shouldRefuseACountBelowOne() {
    // when / then
    assertThatThrownBy(
      () -> new RequiredConfirmations(Map.of(Asset.BTC, 0, Asset.ETH, 12, Asset.USDT, 12, Asset.USDC, 12)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("BTC needs at least one confirmation, got 0");
  }

  @Test
  void shouldAcceptACountOfOne() {
    // when
    var actual = new RequiredConfirmations(Map.of(Asset.BTC, 1, Asset.ETH, 1, Asset.USDT, 1, Asset.USDC, 1));

    // then
    assertThat(actual.of(Asset.BTC)).isEqualTo(1);
  }
}
