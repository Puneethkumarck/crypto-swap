package com.cryptoswap.venue.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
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
}
