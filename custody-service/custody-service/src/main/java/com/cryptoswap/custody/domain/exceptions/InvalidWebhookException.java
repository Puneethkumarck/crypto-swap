package com.cryptoswap.custody.domain.exceptions;

// A vendor webhook whose body is too large, or a signed one whose body cannot be read or names a
// transfer ID of the wrong shape, answered 400. Nothing is fetched from the vendor for it.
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
