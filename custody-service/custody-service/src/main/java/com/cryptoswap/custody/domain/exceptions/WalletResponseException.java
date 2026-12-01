package com.cryptoswap.custody.domain.exceptions;

// The custody vendor answered 2xx with a body that breaks the contract (a required field missing, a body that cannot be read) or a 3xx.
public class WalletResponseException extends InternalException {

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
