package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

public record IssuedActionToken(UUID exchangeId, ActionSecretHash hash, ActionTokenPurpose purpose, Instant issuedAt) {

  public IssuedActionToken {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(hash, "hash");
    Objects.requireNonNull(purpose, "purpose");
    issuedAt = Objects.requireNonNull(issuedAt, "issuedAt").truncatedTo(ChronoUnit.MICROS);
  }
}
