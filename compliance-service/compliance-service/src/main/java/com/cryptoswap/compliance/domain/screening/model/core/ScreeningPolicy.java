package com.cryptoswap.compliance.domain.screening.model.core;

import java.util.Objects;

// What each screening result means for one kind of screening.
public record ScreeningPolicy(Decision onClear, Decision onFlagged, Decision onUnavailable) {

  public ScreeningPolicy {
    Objects.requireNonNull(onClear, "onClear");
    Objects.requireNonNull(onFlagged, "onFlagged");
    Objects.requireNonNull(onUnavailable, "onUnavailable");
  }

  public Decision decide(ScreeningResult result) {
    return switch (result) {
      case CLEAR -> onClear;
      case FLAGGED -> onFlagged;
      case UNAVAILABLE -> onUnavailable;
    };
  }
}
