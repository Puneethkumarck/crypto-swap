package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record AmountCheckResult(AmountCheck check, @Nullable Instant approvalDeadline) {

  public AmountCheckResult {
    Objects.requireNonNull(check, "check");
    if ((check == AmountCheck.DRIFTED) != (approvalDeadline != null)) {
      throw new IllegalArgumentException("A drift, and only one, has an approval deadline");
    }
  }

  public static AmountCheckResult of(AmountCheck check) {
    return new AmountCheckResult(check, null);
  }

  public static AmountCheckResult drifted(Instant approvalDeadline) {
    return new AmountCheckResult(AmountCheck.DRIFTED, approvalDeadline);
  }
}
