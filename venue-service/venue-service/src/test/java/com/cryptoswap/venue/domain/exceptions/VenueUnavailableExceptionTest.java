package com.cryptoswap.venue.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class VenueUnavailableExceptionTest {

  @Test
  void shouldKeepTheCauseOfAnUnreadableAnswer() {
    // given
    var cause = new IOException("Unexpected character");

    // when
    var exception = VenueUnavailableException.unreadableAnswer("Binance", cause);

    // then
    assertThat(exception).hasMessage("Binance gave an answer that cannot be read").hasCause(cause);
  }

  @Test
  void shouldNameTheStatusOfALimitedRateAndKeepTheCause() {
    // given
    var cause = new IOException("Too many requests");

    // when
    var exception = VenueUnavailableException.limitedRate("Binance", 429, cause);

    // then
    assertThat(exception).isNotInstanceOf(VenueServerException.class)
      .hasMessage("Binance limited our request rate with 429")
      .hasCause(cause);
  }

  @Test
  void shouldNameTheBudgetTheVenueOutlasted() {
    // when
    var exception = VenueUnavailableException.noAnswerWithin(Duration.ofSeconds(10));

    // then
    assertThat(exception).isNotInstanceOf(VenueServerException.class)
      .hasMessage("The Venue gave no answer within 10000 ms");
  }
}
