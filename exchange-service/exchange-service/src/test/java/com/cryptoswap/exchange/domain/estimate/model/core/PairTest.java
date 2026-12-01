package com.cryptoswap.exchange.domain.estimate.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.UnsupportedPairException;
import java.util.List;
import org.junit.jupiter.api.Test;

class PairTest {

  @Test
  void shouldListTwelvePairsOfTwoDifferentAssets() {
    // given
    var expected = List.of(
      new Pair(Asset.BTC, Asset.ETH), new Pair(Asset.BTC, Asset.USDT), new Pair(Asset.BTC, Asset.USDC),
      new Pair(Asset.ETH, Asset.BTC), new Pair(Asset.ETH, Asset.USDT), new Pair(Asset.ETH, Asset.USDC),
      new Pair(Asset.USDT, Asset.BTC), new Pair(Asset.USDT, Asset.ETH), new Pair(Asset.USDT, Asset.USDC),
      new Pair(Asset.USDC, Asset.BTC), new Pair(Asset.USDC, Asset.ETH), new Pair(Asset.USDC, Asset.USDT));

    // when
    var actual = Pair.all();

    // then
    assertThat(actual).isEqualTo(expected);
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
    // when
    var actual = new Pair(Asset.BTC, Asset.USDC).toString();

    // then
    assertThat(actual).isEqualTo("BTC to USDC");
  }
}
