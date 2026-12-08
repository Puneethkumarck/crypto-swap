package com.cryptoswap.exchange.domain.creationpause.model;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import java.time.Instant;
import java.util.Objects;

public record PausedCreation(CreationScope scope, UserDetails pausedBy, String reason, Instant pausedAt) {

  public PausedCreation {
    Objects.requireNonNull(scope, "scope");
    Objects.requireNonNull(pausedBy, "pausedBy");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(pausedAt, "pausedAt");
  }
}
