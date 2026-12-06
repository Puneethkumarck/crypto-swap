package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long after its deposit deadline an Expired Exchange still takes a first deposit, which returns it to
// Confirming (#3, story 49); configuration, 7 days by default. When it ends with no deposit, the Deposit Address
// cooldown starts (#33).
public record LateDepositWindow(Duration duration) {

  public LateDepositWindow {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A late-deposit window is positive, got " + duration);
    }
  }
}
