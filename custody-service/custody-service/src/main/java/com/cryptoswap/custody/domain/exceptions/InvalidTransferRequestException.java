package com.cryptoswap.custody.domain.exceptions;

// A transfer request that lacks a field its purpose needs or carries one it forbids. It can never
// succeed, so it is not retryable and its record is dead-lettered.
public class InvalidTransferRequestException extends RuntimeException {

  private InvalidTransferRequestException(String message) {
    super(message);
  }

  public static InvalidTransferRequestException of(String idempotencyReference, String reason) {
    return new InvalidTransferRequestException(
      "Transfer request %s is not valid: %s".formatted(idempotencyReference, reason));
  }
}
