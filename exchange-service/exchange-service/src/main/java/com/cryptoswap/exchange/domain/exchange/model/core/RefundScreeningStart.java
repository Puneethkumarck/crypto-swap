package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record RefundScreeningStart(Kind kind, @Nullable ResultWait resultWait) {

  public enum Kind {
    SCREENING, REFUND_REQUESTED, NONE
  }

  public RefundScreeningStart {
    Objects.requireNonNull(kind, "kind");
    if ((kind == Kind.NONE) != (resultWait == null)) {
      throw new IllegalArgumentException("A screening or a requested refund has a wait, got " + kind);
    }
  }

  public static RefundScreeningStart screening(ResultWait wait) {
    return new RefundScreeningStart(Kind.SCREENING, Objects.requireNonNull(wait, "wait"));
  }

  public static RefundScreeningStart refundRequested(ResultWait wait) {
    return new RefundScreeningStart(Kind.REFUND_REQUESTED, Objects.requireNonNull(wait, "wait"));
  }

  public static RefundScreeningStart none() {
    return new RefundScreeningStart(Kind.NONE, null);
  }
}
