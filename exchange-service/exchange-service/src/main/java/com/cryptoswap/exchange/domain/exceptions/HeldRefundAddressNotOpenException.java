package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class HeldRefundAddressNotOpenException extends RuntimeException {

  private HeldRefundAddressNotOpenException(String message) {
    super(message);
  }

  public static HeldRefundAddressNotOpenException of(UUID exchangeId) {
    return new HeldRefundAddressNotOpenException(
      "Exchange %s holds no such Refund Address for an operator's decision".formatted(exchangeId));
  }
}
