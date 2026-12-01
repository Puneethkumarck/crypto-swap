package com.cryptoswap.venue.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VenueRefusedExceptionTest {

  @Test
  void shouldNameTheVenueAndItsStatusAndKeepTheCause() {
    // given
    var cause = new IllegalStateException("{\"code\":-2015,\"msg\":\"Invalid API-key\"}");

    // when
    var exception = VenueRefusedException.refused("Binance", 401, cause);

    // then
    assertThat(exception).isNotInstanceOf(VenueUnavailableException.class)
      .hasMessage("Binance refused a request built from our configuration with 401")
      .hasCause(cause);
  }
}
