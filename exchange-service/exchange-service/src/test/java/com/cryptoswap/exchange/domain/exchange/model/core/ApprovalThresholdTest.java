package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ApprovalThresholdTest {

  @Test
  void shouldKeepAFractionBetweenZeroAndOne() {
    // when
    var actual = new ApprovalThreshold(new BigDecimal("0.02"));

    // then
    assertThat(actual.fraction()).isEqualTo(new BigDecimal("0.02"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.01", "1", "1.5"})
  void shouldRefuseAFractionOutsideZeroAndOne(String fraction) {
    // when / then
    assertThatThrownBy(() -> new ApprovalThreshold(new BigDecimal(fraction)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An approval threshold is above 0 and below 1, got " + fraction);
  }
}
