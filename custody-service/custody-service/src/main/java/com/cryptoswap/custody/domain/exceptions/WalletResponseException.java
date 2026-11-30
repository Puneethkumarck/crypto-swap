package com.cryptoswap.custody.domain.exceptions;

// The custody vendor answered 2xx with a body that breaks the contract (a required field missing).
public class WalletResponseException extends InternalException {

  private WalletResponseException(String message) {
    super(message);
  }

  public static WalletResponseException unexpectedResponse(String reason) {
    return new WalletResponseException("The custody vendor sent an unexpected response: " + reason);
  }
}
