package com.cryptoswap.exchange.domain.operatoraction.model.core;

import java.util.Objects;

public record OperatorActionSubject(SubjectType type, String reference) {

  public static final int MAX_REFERENCE_LENGTH = 64;

  public OperatorActionSubject {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(reference, "reference");
    if (reference.isBlank() || reference.length() > MAX_REFERENCE_LENGTH) {
      throw new IllegalArgumentException(
        "A subject reference is 1 to %d characters, not blank".formatted(MAX_REFERENCE_LENGTH));
    }
  }
}
