package com.cryptoswap.exchange.domain.exceptions;

public class InvalidClientAddressException extends RuntimeException {

  private InvalidClientAddressException(String message) {
    super(message);
  }

  public static InvalidClientAddressException notOneAddress() {
    return new InvalidClientAddressException("The X-Client-IP header must hold one IP address");
  }
}
