package com.cryptoswap.exchange.domain.exceptions;

public class TooManyOpenExchangesException extends RuntimeException {

  private TooManyOpenExchangesException(String message) {
    super(message);
  }

  public static TooManyOpenExchangesException waitingForDeposit() {
    return new TooManyOpenExchangesException("Too many Exchanges started from your connection are waiting for a "
      + "deposit; send a deposit to one of them or wait for them to expire");
  }
}
