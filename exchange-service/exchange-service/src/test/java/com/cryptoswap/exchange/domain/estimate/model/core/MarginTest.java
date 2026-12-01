package com.cryptoswap.exchange.domain.estimate.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MarginTest {

  @ParameterizedTest
  @ValueSource(strings = {"0", "0.005", "0.999999"})
  void shouldTakeARateFromZeroToBelowOne(String rate) {
    // when
    var actual = new Margin(new BigDecimal(rate));

    // then
    assertThat(actual.rate()).isEqualByComparingTo(rate);
  }

  @ParameterizedTest
  @ValueSource(strings = {"-0.001", "1", "1.5"})
  void shouldRefuseARateOutsideZeroToBelowOne(String rate) {
    // when / then
    assertThatThrownBy(() -> new Margin(new BigDecimal(rate)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Margin is at least 0 and below 1, got " + rate);
  }
}
