package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

// An operator's Refund Address came too late (#42, 409): the refund is requested or being requested, or the Exchange
// has nothing it could refund.
public class RefundAddressNotSettableException extends RuntimeException {

  private RefundAddressNotSettableException(String message) {
    super(message);
  }

  public static RefundAddressNotSettableException of(UUID exchangeId) {
    return new RefundAddressNotSettableException("Exchange %s takes no Refund Address now".formatted(exchangeId));
  }
}
