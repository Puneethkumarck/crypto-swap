package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class RefundAddressNotSettableException extends RuntimeException {

  private RefundAddressNotSettableException(String message) {
    super(message);
  }

  public static RefundAddressNotSettableException of(UUID exchangeId) {
    return new RefundAddressNotSettableException("Exchange %s takes no Refund Address now".formatted(exchangeId));
  }
}
