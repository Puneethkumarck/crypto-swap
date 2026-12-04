package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VenueOrderCapTest {

  @ParameterizedTest
  @ValueSource(ints = {0, -1, 100})
  void shouldRefuseACapOutsideOneTo99(int max) {
    // when / then
    assertThatThrownBy(() -> new VenueOrderCap(max))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Venue Order cap is between 1 and 99, got " + max);
  }

  @Test
  void shouldAllowOrdersUpToTheCap() {
    // given
    var cap = new VenueOrderCap(5);

    // when
    var allowed = new boolean[]{cap.allows(5), cap.allows(6)};

    // then
    assertThat(allowed).containsExactly(true, false);
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1M"})
  void shouldRefuseATimeoutThatIsNotPositive(String duration) {
    // given
    var timeout = Duration.parse(duration);

    // when / then
    assertThatThrownBy(() -> new VenueOrderTimeout(timeout))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Venue Order timeout is positive, got " + timeout);
  }
}
