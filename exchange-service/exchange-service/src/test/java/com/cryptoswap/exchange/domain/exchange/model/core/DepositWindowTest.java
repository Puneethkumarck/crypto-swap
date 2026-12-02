package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DepositWindowTest {

  @Test
  void shouldKeepAPositiveDuration() {
    // when
    var actual = new DepositWindow(Duration.ofHours(24));

    // then
    assertThat(actual.duration()).isEqualTo(Duration.ofHours(24));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1H"})
  void shouldRefuseAWindowThatIsNotPositive(String duration) {
    // when / then
    assertThatThrownBy(() -> new DepositWindow(Duration.parse(duration)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A deposit window is positive, got " + Duration.parse(duration));
  }
}
