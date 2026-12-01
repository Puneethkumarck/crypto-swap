package com.cryptoswap.custody.domain.depositaddress.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReservationTimingsTest {

  @Test
  void shouldWaitAtMostTwoClaims() {
    // when
    var timings = new ReservationTimings(Duration.ofSeconds(15), Duration.ofMillis(100));

    // then
    assertThat(timings.longestWait()).isEqualTo(Duration.ofSeconds(30));
  }

  @ParameterizedTest
  @CsvSource({"PT0S, PT0.1S", "PT15S, PT0S", "PT-1S, PT0.1S", "PT15S, PT-0.1S"})
  void shouldRefuseTimingsThatAreNotPositive(Duration claim, Duration pollInterval) {
    // when / then
    assertThatThrownBy(() -> new ReservationTimings(claim, pollInterval))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Reservation timings must be positive: claim %s, poll interval %s".formatted(claim, pollInterval));
  }

  @ParameterizedTest
  @CsvSource({"PT1S, PT1S", "PT1S, PT2S"})
  void shouldRefuseAPollIntervalNoShorterThanTheClaim(Duration claim, Duration pollInterval) {
    // when / then
    assertThatThrownBy(() -> new ReservationTimings(claim, pollInterval))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The poll interval %s must be shorter than the claim %s".formatted(pollInterval, claim));
  }
}
