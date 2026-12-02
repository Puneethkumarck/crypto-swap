package com.cryptoswap.exchange.domain.creationpause;

import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedCreation;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedScope;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.resumedCreation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.exchange.domain.creationpause.model.CreationPausePage;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.creationpause.model.query.ListCreationPausesQuery;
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
  void shouldListAPageOfThePausedScopes() {
    // given
    var query = new ListCreationPausesQuery(0, 20);
    var page = new CreationPausePage(List.of(pausedScope(CreationScope.ALL), pausedScope(BTC_ETH_SCOPE)), 0, 20, 2);
    given(pauses.findPaused(query)).willReturn(page);

    // when
    var actual = handler.listPaused(query);

    // then
    assertThat(actual).isEqualTo(page);
  }
}
