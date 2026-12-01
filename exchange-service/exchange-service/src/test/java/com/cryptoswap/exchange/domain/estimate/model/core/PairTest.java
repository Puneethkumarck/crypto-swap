package com.cryptoswap.exchange.domain.estimate.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.UnsupportedPairException;
import org.junit.jupiter.api.Test;

class PairTest {

  @Test
  void shouldListTwelvePairsOfTwoDifferentAssets() {
    // when
    var actual = Pair.all();

    // then
    assertThat(actual).hasSize(12).doesNotHaveDuplicates()
      .allSatisfy(pair -> assertThat(pair.send()).isNotEqualTo(pair.receive()));
    assertThat(actual.getFirst()).isEqualTo(new Pair(Asset.BTC, Asset.ETH));
  }

  @Test
  void shouldRefuseTheSameAssetOnBothSides() {
    // when / then
    assertThatThrownBy(() -> new Pair(Asset.ETH, Asset.ETH))
      .isInstanceOf(UnsupportedPairException.class)
      .hasMessage("A pair needs two different Assets, got ETH and ETH");
  }

  @Test
  void shouldNameItsAssets() {
    // then
    assertThat(new Pair(Asset.BTC, Asset.USDC)).hasToString("BTC to USDC");
  }
}
