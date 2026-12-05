package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ActionTokenLifetimeTest {

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1H", "PT0.007S", "PT59S", "P366D"})
  void shouldRefuseALifetimeOutsideOneMinuteToOneYear(String lifetime) {
    // when / then
    assertThatThrownBy(() -> new ActionTokenLifetime(Duration.parse(lifetime)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An action token lifetime is from PT1M to PT8760H, got " + Duration.parse(lifetime));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT1M", "P7D", "P365D"})
  void shouldTakeALifetimeFromOneMinuteToOneYear(String lifetime) {
    // when
    var actual = new ActionTokenLifetime(Duration.parse(lifetime));

    // then
    assertThat(actual.duration()).isEqualTo(Duration.parse(lifetime));
  }
}
