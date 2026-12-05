package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long an Exchange in Awaiting Approval waits for the Guest's answer before its deposit is refunded (ADR-0003,
// #32). It is configuration (#3, story 77).
public record ApprovalTimeout(Duration duration) {

  public ApprovalTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("An approval timeout is positive, got " + duration);
    }
  }
}
