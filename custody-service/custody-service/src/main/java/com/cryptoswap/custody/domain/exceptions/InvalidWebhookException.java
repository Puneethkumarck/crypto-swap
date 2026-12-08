package com.cryptoswap.custody.domain.exceptions;

public class InvalidWebhookException extends RuntimeException {

  private InvalidWebhookException(String message, Throwable cause) {
    super(message, cause);
  }

  private InvalidWebhookException(String message) {
    super(message);
  }

  public static InvalidWebhookException unreadable(Throwable cause) {
    return new InvalidWebhookException("The webhook's body could not be read", cause);
  }

  public static InvalidWebhookException missingField(String field) {
    return new InvalidWebhookException("The webhook's body has no " + field);
  }

  public static InvalidWebhookException tooLarge(int maxBytes) {
    return new InvalidWebhookException("The webhook's body is larger than %d bytes".formatted(maxBytes));
  }

  public static InvalidWebhookException malformedTransferId() {
    return new InvalidWebhookException("The webhook names a transfer ID that is not 32 lowercase hex characters");
  }
}
