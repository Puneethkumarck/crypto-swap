package com.cryptoswap.custody.domain.exceptions;

// The custody vendor answered 2xx with a body that breaks the contract (a required field missing, a body that cannot be
// read) or a 3xx. An answer we cannot use is unavailable (ADR-0019): answered 503 with our own code and tried again, as
// WalletServerException is, so it is not an InternalException, which always maps to 500.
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
