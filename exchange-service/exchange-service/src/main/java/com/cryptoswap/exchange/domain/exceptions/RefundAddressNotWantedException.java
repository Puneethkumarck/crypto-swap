package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class RefundAddressNotWantedException extends RuntimeException {

  private RefundAddressNotWantedException(String message) {
    super(message);
  }

  public static RefundAddressNotWantedException of(UUID exchangeId) {
    return new RefundAddressNotWantedException("Exchange %s wants no Refund Address".formatted(exchangeId));
  }
}
