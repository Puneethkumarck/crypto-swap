package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record RefundFeeQuote(Reading reading, @Nullable CryptoAmount fee) {

  public static final RefundFeeQuote NOT_READ = new RefundFeeQuote(Reading.NOT_READ, null);
  public static final RefundFeeQuote REFUSED = new RefundFeeQuote(Reading.REFUSED, null);

  public enum Reading {
    NOT_READ, READ, REFUSED
  }

  public RefundFeeQuote {
    Objects.requireNonNull(reading, "reading");
    if ((reading == Reading.READ) != (fee != null)) {
      throw new IllegalArgumentException("A fee comes with a read quote only, got " + reading + " " + fee);
    }
  }

  public static RefundFeeQuote of(CryptoAmount fee) {
    return new RefundFeeQuote(Reading.READ, Objects.requireNonNull(fee, "fee"));
  }
}
