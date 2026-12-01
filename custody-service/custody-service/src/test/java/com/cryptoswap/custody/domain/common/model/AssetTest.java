package com.cryptoswap.custody.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssetTest {

  private record AssetFacts(Asset asset, Network network, int decimals) {
  }

  @Test
  void shouldListTheFourAssetsWithTheirNetworkAndDecimals() {
    // given
    var expected = List.of(
      new AssetFacts(Asset.BTC, Network.BITCOIN, 8),
      new AssetFacts(Asset.ETH, Network.ETHEREUM, 18),
      new AssetFacts(Asset.USDT_ERC20, Network.ETHEREUM, 6),
      new AssetFacts(Asset.USDC_ERC20, Network.ETHEREUM, 6));

    // when
    var actual = Arrays.stream(Asset.values())
      .map(asset -> new AssetFacts(asset, asset.network(), asset.decimals()))
      .toList();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldNameEachNetwork() {
    // when
    var names = Arrays.stream(Network.values()).map(Network::displayName).toList();

    // then
    assertThat(names).containsExactly("Bitcoin", "Ethereum");
  }
}
