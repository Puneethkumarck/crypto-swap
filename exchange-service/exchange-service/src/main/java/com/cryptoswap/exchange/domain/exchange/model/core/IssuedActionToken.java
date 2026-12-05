package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

// What is kept of an action token (ADR-0009, #41): the Exchange it acts on (the Exchange's internal id), the hash of
// the token, what it was made for and when, to the microsecond a database column holds. Never the token itself.
public record IssuedActionToken(UUID exchangeId, ActionSecretHash hash, ActionTokenPurpose purpose, Instant issuedAt) {

  public IssuedActionToken {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(hash, "hash");
    Objects.requireNonNull(purpose, "purpose");
    issuedAt = Objects.requireNonNull(issuedAt, "issuedAt").truncatedTo(ChronoUnit.MICROS);
  }
}
