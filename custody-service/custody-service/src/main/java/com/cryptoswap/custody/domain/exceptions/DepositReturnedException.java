package com.cryptoswap.custody.domain.exceptions;

public class DepositReturnedException extends RuntimeException implements RetryableException {

  private DepositReturnedException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DepositReturnedException of(String depositTransferId, String depositAddress, Throwable cause) {
    return new DepositReturnedException(
      "Deposit %s to %s is held by another return".formatted(depositTransferId, depositAddress), cause);
  }
}
