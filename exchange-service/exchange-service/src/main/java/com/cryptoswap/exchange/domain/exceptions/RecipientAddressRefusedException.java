package com.cryptoswap.exchange.domain.exceptions;

public class RecipientAddressRefusedException extends RuntimeException {

  private RecipientAddressRefusedException(String message) {
    super(message);
  }

  public static RecipientAddressRefusedException byScreening() {
    return new RecipientAddressRefusedException(
      "The Recipient Address cannot be used for an Exchange; give another address or contact support");
  }
}
