package com.cryptoswap.exchange.domain.exceptions;

// A creation's X-Client-IP header, which the ingress sets (ADR-0027), does not hold one IP address. The message
// never repeats the value: an address is personal data.
public class InvalidClientAddressException extends RuntimeException {

  private InvalidClientAddressException(String message) {
    super(message);
  }

  public static InvalidClientAddressException notOneAddress() {
    return new InvalidClientAddressException("The X-Client-IP header must hold one IP address");
  }
}
