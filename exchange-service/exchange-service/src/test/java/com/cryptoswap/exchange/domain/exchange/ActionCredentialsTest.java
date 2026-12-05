package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.OTHER_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// What lets a Guest act on an Exchange (ADR-0009, #41): its action secret, or any action token made for it.
@ExtendWith(MockitoExtension.class)
class ActionCredentialsTest {

  @Mock
  private ActionTokenRepository tokens;

  @InjectMocks
  private ActionCredentials credentials;

  @Test
  void shouldAdmitTheExchangesActionSecret() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesFor(exchange.id())).willReturn(List.of(SOME_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_SECRET);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldAdmitTheActionSecretOfAnExchangeWithNoTokens() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesFor(exchange.id())).willReturn(List.of());

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_SECRET);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldAdmitAnyActionTokenMadeForTheExchange() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesFor(exchange.id())).willReturn(List.of(SOME_ACTION_TOKEN.hash(), OTHER_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_TOKEN.value());

    // then
    assertThat(actual).isTrue();
  }

  // The repository answers only the Exchange's own tokens, so one made for another Exchange is not among them.
  @Test
  void shouldRefuseATokenNotMadeForTheExchange() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesFor(exchange.id())).willReturn(List.of(SOME_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, OTHER_ACTION_TOKEN.value());

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldRefuseAValueThatIsNeitherTheSecretNorAToken() {
    // given
    var exchange = createdExchange();
    given(tokens.hashesFor(exchange.id())).willReturn(List.of(SOME_ACTION_TOKEN.hash()));

    // when
    var actual = credentials.admits(exchange, SOME_ACTION_TOKEN.hash().value());

    // then
    assertThat(actual).isFalse();
  }
}
