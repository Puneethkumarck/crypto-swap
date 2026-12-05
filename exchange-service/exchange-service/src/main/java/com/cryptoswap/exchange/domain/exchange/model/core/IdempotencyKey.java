package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.exceptions.InvalidIdempotencyKeyException;
import java.util.Objects;
import java.util.UUID;

// The key a Guest's browser sends with a creation, so a retry finds the Exchange it made, and with a Refund Address it
// gives in Refund Pending, so a retry is answered as the first was (#31): a random (version 4) UUID (ADR-0012).
public record IdempotencyKey(UUID value) {

  private static final int RANDOM_VERSION = 4;
  private static final int IETF_VARIANT = 2;

  public IdempotencyKey {
    Objects.requireNonNull(value, "value");
    if (value.version() != RANDOM_VERSION || value.variant() != IETF_VARIANT) {
      throw InvalidIdempotencyKeyException.notRandom();
    }
  }

  // Only the canonical text of a UUID, in either letter case; UUID.fromString alone also takes
  // shortened forms such as 1-2-3-4-5.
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
