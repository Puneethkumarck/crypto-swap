package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class RecoveryTest {

  @Test
  void shouldAnswerARefundWithNoWait() {
    // when
    var actual = Recovery.refunding();

    // then
    assertThat(actual).isEqualTo(new Recovery(RecoveryKind.REFUND, null, 0));
  }

  @Test
  void shouldAnswerARestartWithNoWait() {
    // when
    var actual = Recovery.restarted();

    // then
    assertThat(actual).isEqualTo(new Recovery(RecoveryKind.RESTART, null, 0));
  }

  @Test
  void shouldRefuseARetryWithoutAWait() {
    // when / then
    assertThatThrownBy(() -> new Recovery(RecoveryKind.RETRIED, null, 1))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A retry answers the wait for its result");
  }
}
