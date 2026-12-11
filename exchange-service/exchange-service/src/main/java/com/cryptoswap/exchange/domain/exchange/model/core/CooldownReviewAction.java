package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record CooldownReviewAction(
  Kind kind,
  String idempotencyKey,
  String reason,
  String operator,
  @Nullable String screeningReference,
  boolean rescreened,
  @Nullable Instant reportMadeAt,
  Instant at) {

  public enum Kind {
    REFUND, KEEP, RESCREEN, REPORT
  }

  public CooldownReviewAction {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(at, "at");
    if ((kind == Kind.REPORT) != (reportMadeAt != null)) {
      throw new IllegalArgumentException("Only a report names when it was made, got " + kind);
    }
    if (kind == Kind.REPORT && screeningReference != null) {
      throw new IllegalArgumentException("A report decides no screening");
    }
    if (rescreened && kind != Kind.REFUND && kind != Kind.RESCREEN) {
      throw new IllegalArgumentException("Only a refund or a re-screen screens again, got " + kind);
    }
  }

  public boolean isDecision() {
    return kind == Kind.REFUND || kind == Kind.KEEP;
  }

  boolean sameAs(CooldownReviewAction other) {
    return kind == other.kind && reason.equals(other.reason) && Objects.equals(reportMadeAt, other.reportMadeAt);
  }
}
