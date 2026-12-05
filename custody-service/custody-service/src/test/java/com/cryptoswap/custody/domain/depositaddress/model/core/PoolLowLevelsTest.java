package com.cryptoswap.custody.domain.depositaddress.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PoolLowLevelsTest {

  private static final PoolCapacities CAPACITIES = new PoolCapacities(Map.of(Asset.BTC, 2, Asset.ETH, 3,
    Asset.USDT_ERC20, 3, Asset.USDC_ERC20, 3));

  @Test
  void shouldKeepLevelsFromZeroToTheCapacity() {
    // when
    var actual = PoolLowLevels.within(Map.of(Asset.BTC, 0, Asset.ETH, 3, Asset.USDT_ERC20, 1, Asset.USDC_ERC20, 2),
      CAPACITIES);

    // then
    assertThat(actual).isEqualTo(new PoolLowLevels(Map.of(Asset.BTC, 0, Asset.ETH, 3, Asset.USDT_ERC20, 1,
      Asset.USDC_ERC20, 2)));
  }

  @Test
  void shouldRefuseALevelAboveTheCapacity() {
    // when / then
    assertThatThrownBy(() -> PoolLowLevels.within(Map.of(Asset.BTC, 3, Asset.ETH, 2, Asset.USDT_ERC20, 2,
      Asset.USDC_ERC20, 2), CAPACITIES))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The BTC pool low level 3 is above its capacity 2");
  }

  @Test
  void shouldRefuseANegativeLevel() {
    // when / then
    assertThatThrownBy(() -> new PoolLowLevels(Map.of(Asset.BTC, -1, Asset.ETH, 2, Asset.USDT_ERC20, 2,
      Asset.USDC_ERC20, 2)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The BTC pool low level is negative: -1");
  }

  @Test
  void shouldRefuseAMissingAsset() {
    // when / then
    assertThatThrownBy(() -> new PoolLowLevels(Map.of(Asset.BTC, 1, Asset.ETH, 2, Asset.USDT_ERC20, 2)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No Deposit Address pool low level for [USDC_ERC20]");
  }

  @Test
  void shouldRefuseNoLevelsAtAll() {
    // when / then
    assertThatThrownBy(() -> new PoolLowLevels(Map.of()))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No Deposit Address pool low level for [BTC, ETH, USDT_ERC20, USDC_ERC20]");
  }

  @Test
  void shouldBeLowOnlyBelowTheLevel() {
    // given
    var levels = new PoolLowLevels(Map.of(Asset.BTC, 0, Asset.ETH, 2, Asset.USDT_ERC20, 0, Asset.USDC_ERC20, 0));

    // when / then
    assertThat(levels.isLow(new DepositAddressPool(Asset.ETH, 3, 1))).isTrue();
    assertThat(levels.isLow(new DepositAddressPool(Asset.ETH, 3, 2))).isFalse();
    assertThat(levels.isLow(new DepositAddressPool(Asset.BTC, 2, 0))).isFalse();
  }
}
