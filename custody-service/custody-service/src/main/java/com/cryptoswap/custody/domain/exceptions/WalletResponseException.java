package com.cryptoswap.custody.domain.exceptions;

public class WalletResponseException extends RuntimeException implements RetryableException {

  private WalletResponseException(String message) {
    super(message);
  }

  private WalletResponseException(String message, Throwable cause) {
    super(message, cause);
  }

  public static WalletResponseException unreadableAnswer(String request, Throwable cause) {
    return new WalletResponseException(
      "The custody vendor sent an unexpected response: an unreadable answer to " + request, cause);
  }

  public static WalletResponseException unexpectedResponse(String reason) {
    return new WalletResponseException("The custody vendor sent an unexpected response: " + reason);
  }
}
