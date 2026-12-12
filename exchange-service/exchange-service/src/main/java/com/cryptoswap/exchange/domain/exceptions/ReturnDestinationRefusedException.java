package com.cryptoswap.exchange.domain.exceptions;

public class ReturnDestinationRefusedException extends RuntimeException {

  private ReturnDestinationRefusedException(String message) {
    super(message);
  }

  public static ReturnDestinationRefusedException byScreening() {
    return new ReturnDestinationRefusedException(
      "The return destination cannot be used; give another address or contact support");
  }
}
