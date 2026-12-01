package com.cryptoswap.compliance.domain.screening.model.core;

import java.util.Objects;

public record CompliancePolicy(Decision onClear, Decision onFlagged, Decision onUnavailable) {

  public static final CompliancePolicy DEFAULT = new CompliancePolicy(Decision.PROCEED, Decision.REFUSE,
    Decision.REFUSE);

  public CompliancePolicy {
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
