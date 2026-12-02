package com.cryptoswap.exchange.domain.creationpause;

import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.ETH_BTC_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedCreation;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.resumedCreation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreationPauseQueryHandlerTest {

  @Mock
  private CreationPauseRepository pauses;

  @InjectMocks
  private CreationPauseQueryHandler handler;

  @Test
  void shouldFindAPairPausedOnItsOwn() {
    // given
    given(pauses.findByScopes(CreationScope.covering(BTC_ETH))).willReturn(List.of(pausedCreation(BTC_ETH_SCOPE)));

    // when
    var actual = handler.isPaused(BTC_ETH);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldFindAPairPausedWithAllPairs() {
    // given
    given(pauses.findByScopes(CreationScope.covering(BTC_ETH)))
      .willReturn(List.of(pausedCreation(CreationScope.ALL), resumedCreation(BTC_ETH_SCOPE)));

    // when
    var actual = handler.isPaused(BTC_ETH);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldFindAPairNotPausedWhenItsPausesWereResumed() {
    // given
    given(pauses.findByScopes(CreationScope.covering(BTC_ETH)))
      .willReturn(List.of(resumedCreation(CreationScope.ALL), resumedCreation(BTC_ETH_SCOPE)));

    // when
    var actual = handler.isPaused(BTC_ETH);

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldFindAPairNeverPausedNotPaused() {
    // given
    given(pauses.findByScopes(CreationScope.covering(BTC_ETH))).willReturn(List.of());

    // when
    var actual = handler.isPaused(BTC_ETH);

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldListThePausedScopesAllPairsFirst() {
    // given
    var ethBtc = pausedCreation(ETH_BTC_SCOPE);
    var all = pausedCreation(CreationScope.ALL);
    var btcEth = pausedCreation(BTC_ETH_SCOPE);
    given(pauses.findPaused()).willReturn(List.of(ethBtc, all, btcEth));

    // when
    var actual = handler.listPaused();

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(List.<CreationPause>of(all, btcEth, ethBtc));
  }
}
