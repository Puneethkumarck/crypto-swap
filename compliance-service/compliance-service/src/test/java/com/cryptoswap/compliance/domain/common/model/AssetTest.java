package com.cryptoswap.compliance.domain.common.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssetTest {

  private record AssetFacts(Asset asset, String coin, String network, int decimals) {
  }

  @Test
  void shouldListTheFourSupportedAssetsOnTheirNetworks() {
    // given
    var expected = List.of(
      new AssetFacts(Asset.BTC, "BTC", "Bitcoin", 8),
      new AssetFacts(Asset.ETH, "ETH", "Ethereum", 18),
      new AssetFacts(Asset.USDT, "USDT", "Ethereum", 6),
      new AssetFacts(Asset.USDC, "USDC", "Ethereum", 6));

    // when
    var actual = Arrays.stream(Asset.values())
      .map(asset -> new AssetFacts(asset, asset.coin(), asset.network(), asset.decimals()))
      .toList();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }
}
