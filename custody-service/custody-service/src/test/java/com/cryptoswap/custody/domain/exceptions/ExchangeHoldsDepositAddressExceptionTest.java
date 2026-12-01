package com.cryptoswap.custody.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExchangeHoldsDepositAddressExceptionTest {

  private static final UUID EXCHANGE_ID = UUID.fromString("6f1c1b0e-8d0e-4a8a-9a57-3f6b1e2c4d5a");

  @Test
  void shouldNameTheExchange() {
    // given
    var cause = new IllegalStateException("duplicate");

    // when
    var exception = ExchangeHoldsDepositAddressException.of(EXCHANGE_ID, cause);

    // then
    assertThat(exception)
      .hasMessage("Exchange 6f1c1b0e-8d0e-4a8a-9a57-3f6b1e2c4d5a was given a Deposit Address by a concurrent request")
      .hasCause(cause);
  }
}
