package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.OTHER_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN_LIFETIME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ActionCredentialsTest {

  private static final Instant LIFETIME_START = SOME_CLOCK.instant().minus(SOME_ACTION_TOKEN_LIFETIME.duration());

  @Mock
  private ActionTokenRepository tokens;

  private ActionCredentials credentials;

  @BeforeEach
  void createCredentials() {
    credentials = new ActionCredentials(tokens, SOME_ACTION_TOKEN_LIFETIME, SOME_CLOCK);
  }

  @Test
  void shouldAdmitTheExchangesActionSecret() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesIssuedAfter(exchange.id(), LIFETIME_START)).willReturn(List.of(SOME_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_SECRET);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldAdmitTheActionSecretOfAnExchangeWithNoTokenWithinTheLifetime() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesIssuedAfter(exchange.id(), LIFETIME_START)).willReturn(List.of());

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_SECRET);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldAdmitAnyActionTokenIssuedWithinTheLifetime() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesIssuedAfter(exchange.id(), LIFETIME_START))
      .willReturn(List.of(SOME_ACTION_TOKEN.hash(), OTHER_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_TOKEN.value());

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldRefuseATokenNotAmongThoseWithinTheLifetime() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesIssuedAfter(exchange.id(), LIFETIME_START)).willReturn(List.of(SOME_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, OTHER_ACTION_TOKEN.value());

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldRefuseAValueThatIsNeitherTheSecretNorAToken() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesIssuedAfter(exchange.id(), LIFETIME_START)).willReturn(List.of(SOME_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_TOKEN.hash().value());

    // then
    assertThat(actual).isFalse();
  }
}
