package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RefundTimeoutTest {

  @Test
  void shouldKeepAPositiveDuration() {
    // when
    var actual = new RefundTimeout(Duration.ofHours(2));

    // then
    assertThat(actual.duration()).isEqualTo(Duration.ofHours(2));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1M"})
  void shouldRefuseATimeoutThatIsNotPositive(String duration) {
    // when / then
    assertThatThrownBy(() -> new RefundTimeout(Duration.parse(duration)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A refund timeout is positive, got " + Duration.parse(duration));
  }
}
