package com.cryptoswap.venue.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssetTest {

  private record AssetFacts(Asset asset, int decimals, Network network) {
  }

  @Test
  void shouldHaveTheFourAssetsWithTheirDecimalsAndNetwork() {
    // given
    var expected = List.of(
      new AssetFacts(Asset.BTC, 8, Network.BITCOIN),
      new AssetFacts(Asset.ETH, 18, Network.ETHEREUM),
      new AssetFacts(Asset.USDT, 6, Network.ETHEREUM),
      new AssetFacts(Asset.USDC, 6, Network.ETHEREUM));

    // when
    var actual = Arrays.stream(Asset.values())
      .map(asset -> new AssetFacts(asset, asset.decimals(), asset.network()))
      .toList();

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
