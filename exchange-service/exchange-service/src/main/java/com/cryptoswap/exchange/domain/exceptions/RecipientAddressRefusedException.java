package com.cryptoswap.exchange.domain.exceptions;

// compliance-service did not let the Recipient Address proceed. Hold counts as a refusal: no Status
// comes before Waiting for an operator to review it in (#3).
public class RecipientAddressRefusedException extends RuntimeException {

  private RecipientAddressRefusedException(String message) {
    super(message);
  }

  public static RecipientAddressRefusedException byScreening() {
    return new RecipientAddressRefusedException(
      "The Recipient Address cannot be used for an Exchange; give another address or contact support");
  }
}
