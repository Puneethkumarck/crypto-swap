package com.cryptoswap.custody.domain.transfer.model.core;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TransferClaimTest {

  @Test
  void shouldRefuseAClaimThatIsNotPositive() {
    // when / then
    assertThatThrownBy(() -> new TransferClaim(Duration.ZERO))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A transfer claim must be positive, not PT0S");
  }
}
