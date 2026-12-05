package com.cryptoswap.exchange.domain.notice.model.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmailTest {

  @Test
  void shouldNeverPrintTheRecipientOrTheText() {
    // given
    var email = new Email("guest@example.com", "Your Exchange is finished", "https://x/#secret=abc");

    // when
    var actual = email.toString();

    // then
    assertThat(actual).isEqualTo("Email[to=hidden, subject=Your Exchange is finished, text=hidden]");
  }
}
