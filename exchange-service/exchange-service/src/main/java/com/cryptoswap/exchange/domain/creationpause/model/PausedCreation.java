package com.cryptoswap.exchange.domain.creationpause.model;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import java.time.Instant;
import java.util.Objects;

// A scope paused now, as the list of what is paused reads it: who paused it, why and when.
public record PausedCreation(CreationScope scope, UserDetails pausedBy, String reason, Instant pausedAt) {

  public PausedCreation {
    Objects.requireNonNull(scope, "scope");
    Objects.requireNonNull(pausedBy, "pausedBy");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(pausedAt, "pausedAt");
  }
}
