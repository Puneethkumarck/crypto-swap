package com.cryptoswap.exchange.domain.exchange.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.exceptions.InvalidIdempotencyKeyException;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdempotencyKeyTest {

  @ParameterizedTest
  @ValueSource(strings = {"8d6e4b2a-1f3c-4e5d-8b7a-9c0d1e2f3a4b", "8D6E4B2A-1F3C-4E5D-8B7A-9C0D1E2F3A4B"})
  void shouldTakeARandomUuidInEitherCase(String text) {
    // when
    var actual = IdempotencyKey.parse(text);

    // then
    assertThat(actual).isEqualTo(new IdempotencyKey(UUID.fromString("8d6e4b2a-1f3c-4e5d-8b7a-9c0d1e2f3a4b")));
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "not-a-uuid",
    "",
    // Shortened: UUID.fromString takes it, but it is not a UUID's text.
    "1-2-3-4-5",
    // Time-based (version 1).
    "c232ab00-9414-11ec-b3c8-9f6bdeced846",
    // Time-ordered (version 7).
    "01936b2e-1e3c-7a2b-9c4d-5e6f7a8b9c0d",
    // Version 4 with the wrong variant.
    "8d6e4b2a-1f3c-4e5d-cb7a-9c0d1e2f3a4b",
    // Surrounding space.
    " 8d6e4b2a-1f3c-4e5d-8b7a-9c0d1e2f3a4b"})
  void shouldRefuseAnythingButARandomUuid(String text) {
    // when / then
    assertThatThrownBy(() -> IdempotencyKey.parse(text))
      .isInstanceOf(InvalidIdempotencyKeyException.class)
      .hasMessage("The Idempotency-Key header must be a random (version 4) UUID");
  }

  @ParameterizedTest
  @ValueSource(strings = {"8d6e4b2a-1f3c-4e5d-8b7a-9c0d1e2f3a4b"})
  void shouldPrintTheUuid(String text) {
    // given
    var key = IdempotencyKey.parse(text);

    // when
    var actual = key.toString();

    // then
    assertThat(actual).isEqualTo(text);
  }
}
