package com.cryptoswap.exchange.domain.exceptions;

public class RefundAddressRefusedException extends RuntimeException {

  private RefundAddressRefusedException(String message) {
    super(message);
  }

  public static RefundAddressRefusedException byScreening() {
    return new RefundAddressRefusedException(
      "The Refund Address cannot be used for an Exchange; give another address or contact support");
  }
}
