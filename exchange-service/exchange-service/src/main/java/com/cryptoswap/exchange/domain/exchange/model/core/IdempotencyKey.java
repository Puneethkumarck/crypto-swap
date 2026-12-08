package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.exceptions.InvalidIdempotencyKeyException;
import java.util.Objects;
import java.util.UUID;

public record IdempotencyKey(UUID value) {

  private static final int RANDOM_VERSION = 4;
  private static final int IETF_VARIANT = 2;

  public IdempotencyKey {
    Objects.requireNonNull(value, "value");
    if (value.version() != RANDOM_VERSION || value.variant() != IETF_VARIANT) {
      throw InvalidIdempotencyKeyException.notRandom();
    }
  }

  public static IdempotencyKey parse(String text) {
    UUID value;
    try {
      value = UUID.fromString(text);
    } catch (IllegalArgumentException e) {
      throw InvalidIdempotencyKeyException.notRandom();
    }
    if (!value.toString().equalsIgnoreCase(text)) {
      throw InvalidIdempotencyKeyException.notRandom();
    }
    return new IdempotencyKey(value);
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
