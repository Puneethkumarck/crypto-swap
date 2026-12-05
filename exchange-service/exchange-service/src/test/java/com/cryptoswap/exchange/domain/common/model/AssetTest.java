package com.cryptoswap.exchange.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssetTest {

  private record Shape(Asset asset, Network network, int decimals) {
  }

  @Test
  void shouldCarryItsNetworkAndDecimals() {
    // given
    var expected = List.of(new Shape(Asset.BTC, Network.BITCOIN, 8), new Shape(Asset.ETH, Network.ETHEREUM, 18),
      new Shape(Asset.USDT, Network.ETHEREUM, 6), new Shape(Asset.USDC, Network.ETHEREUM, 6));

    // when
    var actual = Arrays.stream(Asset.values()).map(asset -> new Shape(asset, asset.network(), asset.decimals()))
      .toList();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldPayItsOwnNetworkFeeOnlyForBtcAndEth() {
    // when
    var actual = Arrays.stream(Asset.values()).filter(Asset::paysItsOwnNetworkFee).toList();

    // then
    assertThat(actual).containsExactly(Asset.BTC, Asset.ETH);
  }
}
