package com.cryptoswap.custody.domain.exceptions;

public class InvalidTransferRequestException extends RuntimeException {

  private InvalidTransferRequestException(String message) {
    super(message);
  }

  public static InvalidTransferRequestException of(String idempotencyReference, String reason) {
    return new InvalidTransferRequestException(
      "Transfer request %s is not valid: %s".formatted(idempotencyReference, reason));
  }
}
