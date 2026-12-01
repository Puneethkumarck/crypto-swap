package com.cryptoswap.custody.domain.depositaddress.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PoolCapacitiesTest {

  @Test
  void shouldGiveTheCapacityOfEachAsset() {
    // given
    var capacities = new PoolCapacities(Map.of(Asset.BTC, 2, Asset.ETH, 0, Asset.USDT_ERC20, 3, Asset.USDC_ERC20, 4));

    // when / then
    assertThat(capacities.capacityOf(Asset.BTC)).isEqualTo(2);
    assertThat(capacities.capacityOf(Asset.ETH)).isZero();
    assertThat(capacities.capacityOf(Asset.USDC_ERC20)).isEqualTo(4);
  }

  @Test
  void shouldRefuseAMissingAsset() {
    // when / then
    assertThatThrownBy(() -> new PoolCapacities(Map.of(Asset.BTC, 2, Asset.ETH, 3)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No Deposit Address pool capacity for [USDT_ERC20, USDC_ERC20]");
  }

  @Test
  void shouldRefuseANegativeCapacity() {
    // when / then
    assertThatThrownBy(() -> new PoolCapacities(
      Map.of(Asset.BTC, -1, Asset.ETH, 3, Asset.USDT_ERC20, 3, Asset.USDC_ERC20, 3)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The BTC pool capacity is negative: -1");
  }

  @Test
  void shouldReportTheRemainingSizeOfAPool() {
    // when / then
    assertThat(DepositAddressPool.of(Asset.USDT_ERC20, 3, 1))
      .isEqualTo(new DepositAddressPool(Asset.USDT_ERC20, 3, 2));
    assertThat(DepositAddressPool.of(Asset.USDT_ERC20, 3, 3))
      .isEqualTo(new DepositAddressPool(Asset.USDT_ERC20, 3, 0));
    assertThat(DepositAddressPool.of(Asset.USDT_ERC20, 2, 3))
      .isEqualTo(new DepositAddressPool(Asset.USDT_ERC20, 2, 0));
  }
}
