package com.cryptoswap.venue.domain.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import org.junit.jupiter.api.Test;

class PairTest {

  @Test
  void shouldHoldTwoDifferentAssets() {
    // when
    var pair = new Pair(Asset.BTC, Asset.ETH);

    // then
    assertThat(pair.send()).isEqualTo(Asset.BTC);
    assertThat(pair.receive()).isEqualTo(Asset.ETH);
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSides() {
    // when / then
    assertThatThrownBy(() -> new Pair(Asset.USDT, Asset.USDT))
      .isInstanceOf(UnsupportedPairException.class)
      .hasMessage("A pair needs two different Assets, got USDT and USDT");
  }

  @Test
  void shouldEnumerateTheTwelveOrderedPairs() {
    // when
    var pairs = Pair.all();

    // then
    assertThat(pairs).hasSize(12).doesNotHaveDuplicates()
      .contains(new Pair(Asset.BTC, Asset.USDC), new Pair(Asset.USDC, Asset.BTC))
      .allSatisfy(pair -> assertThat(pair.send()).isNotEqualTo(pair.receive()));
  }
}
