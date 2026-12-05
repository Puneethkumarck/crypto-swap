package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ApprovalTimeoutTest {

  @Test
  void shouldKeepAPositiveDuration() {
    // when
    var actual = new ApprovalTimeout(Duration.ofHours(24));

    // then
    assertThat(actual.duration()).isEqualTo(Duration.ofHours(24));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1M"})
  void shouldRefuseATimeoutThatIsNotPositive(String duration) {
    // when / then
    assertThatThrownBy(() -> new ApprovalTimeout(Duration.parse(duration)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An approval timeout is positive, got " + Duration.parse(duration));
  }
}
