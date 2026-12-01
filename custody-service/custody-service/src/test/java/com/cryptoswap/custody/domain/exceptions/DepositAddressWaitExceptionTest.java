package com.cryptoswap.custody.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DepositAddressWaitExceptionTest {

  @Test
  void shouldKeepTheInterruptionAsItsCause() {
    // given
    var interruption = new InterruptedException("shutting down");

    // when
    var exception = DepositAddressWaitException.interrupted(interruption);

    // then
    assertThat(exception)
      .hasMessage("Interrupted while waiting for a concurrent assignment")
      .hasCause(interruption)
      .isInstanceOf(InternalException.class);
  }
}
