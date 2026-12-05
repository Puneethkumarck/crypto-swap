package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// What the checks before the sweep answer the Workflow (#30, #32): the outcome and, when the Exchange waits in
// Awaiting Approval, the deadline for the Guest's answer, which only a drift has.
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
