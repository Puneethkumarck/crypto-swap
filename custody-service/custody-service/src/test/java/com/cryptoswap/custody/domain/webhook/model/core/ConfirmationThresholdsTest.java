package com.cryptoswap.custody.domain.webhook.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ConfirmationThresholdsTest {

  @Test
  void shouldGiveTheRequiredConfirmationsOfEachAsset() {
    // given
    var thresholds = new ConfirmationThresholds(
      Map.of(Asset.BTC, 2, Asset.ETH, 12, Asset.USDT_ERC20, 0, Asset.USDC_ERC20, 20));

    // when
    var required = thresholds.requiredFor(Asset.USDC_ERC20);

    // then
    assertThat(required).isEqualTo(20);
  }

  @Test
  void shouldAcceptZeroConfirmations() {
    // given
    var thresholds = new ConfirmationThresholds(
      Map.of(Asset.BTC, 0, Asset.ETH, 12, Asset.USDT_ERC20, 12, Asset.USDC_ERC20, 12));

    // when
    var required = thresholds.requiredFor(Asset.BTC);

    // then
    assertThat(required).isZero();
  }

  @Test
  void shouldRefuseAMissingAsset() {
    // when / then
    assertThatThrownBy(() -> new ConfirmationThresholds(Map.of(Asset.BTC, 2, Asset.ETH, 12)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No required confirmations for [USDT_ERC20, USDC_ERC20]");
  }

  @Test
  void shouldRefuseAnEmptyConfiguration() {
    // when / then
    assertThatThrownBy(() -> new ConfirmationThresholds(Map.of()))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No required confirmations for [BTC, ETH, USDT_ERC20, USDC_ERC20]");
  }

  @Test
  void shouldRefuseAnAssetWithoutACount() {
    // given
    var required = new HashMap<Asset, Integer>(Map.of(Asset.ETH, 12, Asset.USDT_ERC20, 12, Asset.USDC_ERC20, 12));
    required.put(Asset.BTC, null);

    // when / then
    assertThatThrownBy(() -> new ConfirmationThresholds(required))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No required confirmations for [BTC]");
  }

  @Test
  void shouldRefuseANegativeCount() {
    // when / then
    assertThatThrownBy(() -> new ConfirmationThresholds(
      Map.of(Asset.BTC, 2, Asset.ETH, -1, Asset.USDT_ERC20, 12, Asset.USDC_ERC20, 12)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The required confirmations of ETH are negative: -1");
  }
}
