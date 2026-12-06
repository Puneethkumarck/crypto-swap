package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AddressCooldownTest {

  @Test
  void shouldKeepAPositiveDuration() {
    // when
    var actual = new AddressCooldown(Duration.ofDays(7));

    // then
    assertThat(actual.duration()).isEqualTo(Duration.ofDays(7));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1M"})
  void shouldRefuseACooldownThatIsNotPositive(String duration) {
    // when / then
    assertThatThrownBy(() -> new AddressCooldown(Duration.parse(duration)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Deposit Address cooldown is positive, got " + Duration.parse(duration));
  }
}
