package com.cryptoswap.venue.domain.depositwatch.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DepositWatchLimitsTest {

  @Test
  void shouldAcceptPositiveLimits() {
    // when
    var limits = new DepositWatchLimits(1, 1);

    // then
    assertThat(limits).isEqualTo(new DepositWatchLimits(1, 1));
  }

  @ParameterizedTest
  @CsvSource({"0, 100", "5, 0"})
  void shouldRefuseALimitBelowOne(int maxFailedChecks, int watchesPerPoll) {
    // when / then
    assertThatThrownBy(() -> new DepositWatchLimits(maxFailedChecks, watchesPerPoll))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Limits must be positive, got maxFailedChecks=%d watchesPerPoll=%d", maxFailedChecks,
        watchesPerPoll);
  }
}
