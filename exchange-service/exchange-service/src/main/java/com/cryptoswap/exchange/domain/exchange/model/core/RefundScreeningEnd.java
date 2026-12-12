package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record RefundScreeningEnd(Kind kind, @Nullable ResultWait resultWait) {

  public enum Kind {
    REFUND_REQUESTED, UNAVAILABLE, STOPPED, IGNORED
  }

  public RefundScreeningEnd {
    Objects.requireNonNull(kind, "kind");
    if ((kind == Kind.REFUND_REQUESTED) != (resultWait != null)) {
      throw new IllegalArgumentException("Only a requested refund has a wait, got " + kind);
    }
  }

  public static RefundScreeningEnd refundRequested(ResultWait wait) {
    return new RefundScreeningEnd(Kind.REFUND_REQUESTED, Objects.requireNonNull(wait, "wait"));
  }

  public static RefundScreeningEnd unavailable() {
    return new RefundScreeningEnd(Kind.UNAVAILABLE, null);
  }

  public static RefundScreeningEnd stopped() {
    return new RefundScreeningEnd(Kind.STOPPED, null);
  }

  public static RefundScreeningEnd ignored() {
    return new RefundScreeningEnd(Kind.IGNORED, null);
  }
}
