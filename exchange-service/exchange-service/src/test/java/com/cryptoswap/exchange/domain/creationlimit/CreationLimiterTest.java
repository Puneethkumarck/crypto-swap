package com.cryptoswap.exchange.domain.creationlimit;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_CLIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_CREATION_LIMITS;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY_HASHER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import com.cryptoswap.exchange.domain.exceptions.CreationRateLimitedException;
import com.cryptoswap.exchange.domain.exceptions.TooManyOpenExchangesException;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreationLimiterTest {

  private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
  // SOME_CREATION_LIMITS: 3 attempts an hour, 2 Exchanges waiting for a deposit.
  private static final Instant WINDOW_START = NOW.minus(Duration.ofHours(1));

  @Mock
  private CreationAttemptRepository attempts;
  @Mock
  private ExchangeRepository exchanges;

  private CreationLimiter limiter;

  @BeforeEach
  void setUp() {
    limiter = new CreationLimiter(attempts, exchanges, SOME_IP_KEY_HASHER, SOME_CREATION_LIMITS,
      Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldAdmitWithinBothLimitsAndGiveTheIpKey() {
    // given
    given(attempts.countAfter(SOME_IP_KEY, WINDOW_START)).willReturn(3L);
    given(exchanges.countByCreationIpKey(SOME_IP_KEY)).willReturn(1L);

    // when
    var actual = limiter.admit(SOME_CLIENT_ADDRESS);

    // then
    assertThat(actual).isEqualTo(SOME_IP_KEY);
  }

  @Test
  void shouldRecordTheAttemptBeforeCountingIt() {
    // given
    given(attempts.countAfter(SOME_IP_KEY, WINDOW_START)).willReturn(1L);
    given(exchanges.countByCreationIpKey(SOME_IP_KEY)).willReturn(0L);

    // when
    limiter.admit(SOME_CLIENT_ADDRESS);

    // then
    var order = inOrder(attempts, exchanges);
    then(attempts).should(order).record(SOME_IP_KEY, NOW);
    then(attempts).should(order).countAfter(SOME_IP_KEY, WINDOW_START);
    then(exchanges).should(order).countByCreationIpKey(SOME_IP_KEY);
  }

  @Test
  void shouldRefuseAnAttemptOverTheRateLimitWithoutCountingExchanges() {
    // given
    given(attempts.countAfter(SOME_IP_KEY, WINDOW_START)).willReturn(4L);

    // when / then
    assertThatThrownBy(() -> limiter.admit(SOME_CLIENT_ADDRESS))
      .isInstanceOf(CreationRateLimitedException.class)
      .hasMessage("Too many Exchanges were started from your connection recently; try again later");
    then(exchanges).should(never()).countByCreationIpKey(SOME_IP_KEY);
  }

  @Test
  void shouldRefuseWhenTheCapOfExchangesWaitingForADepositIsReached() {
    // given
    given(attempts.countAfter(SOME_IP_KEY, WINDOW_START)).willReturn(1L);
    given(exchanges.countByCreationIpKey(SOME_IP_KEY)).willReturn(2L);

    // when / then
    assertThatThrownBy(() -> limiter.admit(SOME_CLIENT_ADDRESS))
      .isInstanceOf(TooManyOpenExchangesException.class)
      .hasMessage("Too many Exchanges started from your connection are waiting for a deposit; send a deposit to "
        + "one of them or wait for them to expire");
  }

  @Test
  void shouldDeleteTheAttemptsOlderThanTheWindow() {
    // given
    given(attempts.deleteBefore(WINDOW_START)).willReturn(5L);

    // when
    var actual = limiter.deleteAttemptsPastTheWindow();

    // then
    assertThat(actual).isEqualTo(5L);
  }
}
