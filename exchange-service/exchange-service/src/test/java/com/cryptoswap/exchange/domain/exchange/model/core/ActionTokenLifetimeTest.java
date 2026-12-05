package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ActionTokenLifetimeTest {

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1H"})
  void shouldRefuseALifetimeThatIsNotPositive(String lifetime) {
    // when / then
    assertThatThrownBy(() -> new ActionTokenLifetime(Duration.parse(lifetime)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An action token lifetime is positive, got " + Duration.parse(lifetime));
  }
}
