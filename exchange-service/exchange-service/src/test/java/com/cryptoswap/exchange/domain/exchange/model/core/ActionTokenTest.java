package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ActionTokenTest {

  @Test
  void shouldHashAsTheActionSecretIsHashed() {
    // when
    var actual = SOME_ACTION_TOKEN.hash();

    // then
    assertThat(actual).isEqualTo(ActionSecretHash.of("tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));
  }

  @Test
  void shouldNeverPrintTheToken() {
    // when
    var actual = SOME_ACTION_TOKEN.toString();

    // then
    assertThat(actual).isEqualTo("ActionToken[hidden]");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
    "tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
    "tokn+AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "tokn/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
  void shouldRefuseAnythingButBase64urlOf32Bytes(String value) {
    // when / then
    assertThatThrownBy(() -> new ActionToken(value))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An action token is 43 base64url characters");
  }
}
