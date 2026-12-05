package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

// A Refund Address was given to an Exchange that wants none: no refund is due, or one is already on file (#31, 409).
public class RefundAddressNotWantedException extends RuntimeException {

  private RefundAddressNotWantedException(String message) {
    super(message);
  }

  public static RefundAddressNotWantedException of(UUID exchangeId) {
    return new RefundAddressNotWantedException("Exchange %s wants no Refund Address".formatted(exchangeId));
  }
}
