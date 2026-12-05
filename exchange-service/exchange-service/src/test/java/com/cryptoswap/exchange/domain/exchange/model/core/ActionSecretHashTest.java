package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ActionSecretHashTest {

  @Test
  void shouldKeepTheSha256OfTheSecret() {
    // when
    var actual = ActionSecretHash.of("abc");

    // then (FIPS 180-2's example)
    assertThat(actual).isEqualTo(new ActionSecretHash(
      "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
  }

  @Test
  void shouldNeverPrintTheHash() {
    // given
    var hash = ActionSecretHash.of("abc");

    // when
    var actual = hash.toString();

    // then
    assertThat(actual).isEqualTo("ActionSecretHash[hidden]");
  }

  @Test
  void shouldMatchTheSecretThatMadeIt() {
    // given
    var hash = ActionSecretHash.of("abc");

    // when
    var actual = hash.matches("abc");

    // then
    assertThat(actual).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"abd", "ABC", "", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"})
  void shouldMatchNoOtherSecret(String secret) {
    // given
    var hash = ActionSecretHash.of("abc");

    // when
    var actual = hash.matches(secret);

    // then
    assertThat(actual).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD",
    "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad0"})
  void shouldRefuseAnythingButAHexSha256(String value) {
    // when / then
    assertThatThrownBy(() -> new ActionSecretHash(value))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An action secret hash is 64 lower-case hexadecimal characters");
  }
}
