package com.cryptoswap.exchange.domain.creationpause.model.core;

import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.ETH_BTC_SCOPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import com.cryptoswap.exchange.domain.exceptions.UnsupportedPairException;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CreationScopeTest {

  @Test
  void shouldNameAllPairs() {
    // when
    var actual = CreationScope.ALL.reference();

    // then
    assertThat(actual).isEqualTo("ALL");
  }

  @Test
  void shouldNameAPairBySendThenReceive() {
    // when
    var actual = BTC_ETH_SCOPE.reference();

    // then
    assertThat(actual).isEqualTo("BTC-ETH");
  }

  @Test
  void shouldReadEveryScopeBackFromItsReference() {
    // given
    var scopes = Stream.concat(Stream.of(CreationScope.ALL), Pair.all().stream().map(CreationScope::of)).toList();

    // when
    var actual = scopes.stream().map(scope -> CreationScope.parse(scope.reference())).toList();

    // then
    assertThat(actual).isEqualTo(scopes);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "all", "BTC", "BTC-ETH-USDT", "BTC_ETH"})
  void shouldReadNoScopeFromAnotherReference(String reference) {
    // when / then
    assertThatThrownBy(() -> CreationScope.parse(reference))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No creation scope is %s".formatted(reference));
  }

  @Test
  void shouldReadNoScopeForAnUnknownAsset() {
    // when / then
    assertThatThrownBy(() -> CreationScope.parse("BTC-DOGE"))
      .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldReadNoScopeForTheSameAssetOnBothSides() {
    // when / then
    assertThatThrownBy(() -> CreationScope.parse("BTC-BTC"))
      .isInstanceOf(UnsupportedPairException.class);
  }

  @Test
  void shouldBeCoveredByAllPairsAndThePairItself() {
    // when
    var actual = CreationScope.covering(BTC_ETH);

    // then
    assertThat(actual).containsExactly(CreationScope.ALL, BTC_ETH_SCOPE);
  }

  @Test
  void shouldBeTheSubjectOfItsOperatorActions() {
    // when
    var actual = BTC_ETH_SCOPE.subject();

    // then
    assertThat(actual).isEqualTo(new OperatorActionSubject(SubjectType.CREATION, "BTC-ETH"));
  }

  @Test
  void shouldOrderAllPairsFirstThenThePairsInTheirFixedOrder() {
    // given
    var usdcBtc = CreationScope.of(new Pair(Asset.USDC, Asset.BTC));
    var scopes = List.of(usdcBtc, ETH_BTC_SCOPE, CreationScope.ALL, BTC_ETH_SCOPE);

    // when
    var actual = scopes.stream().sorted(CreationScope.ORDER).toList();

    // then
    assertThat(actual).containsExactly(CreationScope.ALL, BTC_ETH_SCOPE, ETH_BTC_SCOPE, usdcBtc);
  }

  @Test
  void shouldReadAsAllPairs() {
    // when
    var actual = CreationScope.ALL.toString();

    // then
    assertThat(actual).isEqualTo("all pairs");
  }

  @Test
  void shouldReadAsItsPair() {
    // when
    var actual = BTC_ETH_SCOPE.toString();

    // then
    assertThat(actual).isEqualTo("BTC to ETH");
  }
}
