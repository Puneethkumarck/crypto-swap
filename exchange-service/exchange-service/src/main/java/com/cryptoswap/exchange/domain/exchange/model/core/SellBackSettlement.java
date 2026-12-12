package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record SellBackSettlement(Kind kind, @Nullable ResultWait resultWait) {

  public enum Kind {
    SHORTFALL, SURPLUS, NONE
  }

  public SellBackSettlement {
    Objects.requireNonNull(kind, "kind");
    if ((kind == Kind.NONE) != (resultWait == null)) {
      throw new IllegalArgumentException("A shortfall or a surplus is waited for, nothing else is");
    }
  }

  public static SellBackSettlement shortfall(String origin) {
    return new SellBackSettlement(Kind.SHORTFALL, new ResultWait(origin, Duration.ZERO));
  }

  public static SellBackSettlement surplus(ResultWait resultWait) {
    return new SellBackSettlement(Kind.SURPLUS, resultWait);
  }

  public static SellBackSettlement none() {
    return new SellBackSettlement(Kind.NONE, null);
  }
}
