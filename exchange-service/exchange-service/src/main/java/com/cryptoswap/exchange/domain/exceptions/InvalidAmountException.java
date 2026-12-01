package com.cryptoswap.exchange.domain.exceptions;

// The amount a Guest entered is not a positive plain decimal, such as 0.5.
public class InvalidAmountException extends RuntimeException {

  private InvalidAmountException(String message) {
    super(message);
  }

  public static InvalidAmountException notAPositiveDecimal() {
    return new InvalidAmountException("The amount must be a positive decimal number such as 0.5");
  }
}
