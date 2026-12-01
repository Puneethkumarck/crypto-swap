package com.cryptoswap.custody.domain.exceptions;

// A vendor webhook without a valid signature under our webhook secret (ADR-0012); answered 401.
// The message names no secret and no signature.
public class WebhookSignatureException extends RuntimeException {

  private WebhookSignatureException(String message) {
    super(message);
  }

  public static WebhookSignatureException missing() {
    return new WebhookSignatureException("The webhook carries no signature");
  }

  public static WebhookSignatureException invalid() {
    return new WebhookSignatureException("The webhook's signature does not match its body");
  }
}
