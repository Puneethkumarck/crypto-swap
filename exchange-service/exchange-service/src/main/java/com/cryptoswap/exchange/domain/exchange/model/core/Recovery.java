package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record Recovery(RecoveryKind kind, @Nullable ResultWait resultWait, int number) {

  public Recovery {
    Objects.requireNonNull(kind, "kind");
    if (kind == RecoveryKind.RETRIED && resultWait == null) {
      throw new IllegalArgumentException("A retry answers the wait for its result");
    }
  }

  public static Recovery retried(ResultWait wait, int number) {
    return new Recovery(RecoveryKind.RETRIED, wait, number);
  }

  public static Recovery returning() {
    return new Recovery(RecoveryKind.RETURN, null, 0);
  }

  public static Recovery sellingBack() {
    return new Recovery(RecoveryKind.SELL_BACK, null, 0);
  }

  public static Recovery refunding() {
    return new Recovery(RecoveryKind.REFUND, null, 0);
  }

  public static Recovery restarted() {
    return new Recovery(RecoveryKind.RESTART, null, 0);
  }

  public static Recovery none() {
    return new Recovery(RecoveryKind.NONE, null, 0);
  }
}
