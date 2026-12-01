package com.cryptoswap.venue.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class VenueServerExceptionTest {

  @Test
  void shouldNameTheVenueThatDidNotAnswerAndKeepTheCause() {
    // given
    var cause = new IOException("Read timed out");

    // when
    var exception = VenueServerException.noAnswer("Binance", cause);

    // then
    assertThat(exception).isInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance did not answer")
      .hasCause(cause);
  }
}
