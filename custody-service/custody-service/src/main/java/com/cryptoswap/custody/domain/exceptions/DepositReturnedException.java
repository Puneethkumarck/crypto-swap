package com.cryptoswap.custody.domain.exceptions;

// Another return holds the deposit: the database refused a second hold of it. Trying again finds
// that return, or, once it has failed, takes the deposit.
public class DepositReturnedException extends RuntimeException implements RetryableException {

  private DepositReturnedException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DepositReturnedException of(String depositTransferId, String depositAddress, Throwable cause) {
    return new DepositReturnedException(
      "Deposit %s to %s is held by another return".formatted(depositTransferId, depositAddress), cause);
  }
}
