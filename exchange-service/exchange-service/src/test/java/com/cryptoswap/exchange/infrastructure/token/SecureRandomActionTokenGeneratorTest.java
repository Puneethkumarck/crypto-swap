package com.cryptoswap.exchange.infrastructure.token;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SecureRandomActionTokenGeneratorTest {

  private final SecureRandomActionTokenGenerator generator = new SecureRandomActionTokenGenerator();

  @Test
  void shouldMake43CharactersOfUnpaddedBase64url() {
    // when
    var actual = generator.next();

    // then
    assertThat(actual.value()).matches("[A-Za-z0-9_-]{43}");
  }

  @Test
  void shouldMakeADifferentTokenEachTime() {
    // given
    var first = generator.next();

    // when
    var second = generator.next();

    // then
    assertThat(second).isNotEqualTo(first);
  }
}
