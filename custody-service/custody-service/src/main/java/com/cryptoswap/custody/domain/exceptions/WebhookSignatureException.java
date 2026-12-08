package com.cryptoswap.custody.domain.exceptions;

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
