package com.cryptoswap.venue.domain.venueorder.model.core;

import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.VENUE_ORDER_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.VenueOrderFixtures.venueFill;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class VenueFillTest {

  @Test
  void shouldRefuseANegativeTradableRemainder() {
    // given
    var tradable = new BigDecimal("-0.1");

    // when/then
    assertThatThrownBy(() -> new VenueFill(VENUE_ORDER_REFERENCE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO,
      tradable))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("tradableRemainder must not be negative, got -0.1");
  }

  @Test
  void shouldKeepTheTradableRemainderWithoutTrailingZeros() {
    // given
    var expected = venueFill("1.2", "3600", "3.6", "0.8");

    // when
    var fill = new VenueFill(VENUE_ORDER_REFERENCE, new BigDecimal("1.2"), new BigDecimal("3600"),
      new BigDecimal("3.6"), new BigDecimal("0.800"));

    // then
    assertThat(fill).isEqualTo(expected);
  }
}
