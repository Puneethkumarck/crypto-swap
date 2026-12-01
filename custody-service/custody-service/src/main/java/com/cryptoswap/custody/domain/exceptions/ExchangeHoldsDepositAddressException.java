package com.cryptoswap.custody.domain.exceptions;

import java.util.UUID;

// A concurrent assignment for the same Exchange committed first. Pool locks are per Asset, so
// only the database's unique constraint on the Exchange ID sees two Assets asked for at once.
public class ExchangeHoldsDepositAddressException extends RuntimeException {

  private ExchangeHoldsDepositAddressException(String message, Throwable cause) {
    super(message, cause);
  }

  public static ExchangeHoldsDepositAddressException of(UUID exchangeId, Throwable cause) {
    return new ExchangeHoldsDepositAddressException(
      "Exchange %s was given a Deposit Address by a concurrent request".formatted(exchangeId), cause);
  }
}
