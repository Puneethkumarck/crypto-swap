package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

// No Exchange has this Exchange ID.
public class ExchangeNotFoundException extends RuntimeException {

  private ExchangeNotFoundException(String message) {
    super(message);
  }

  public static ExchangeNotFoundException of(UUID exchangeId) {
    return new ExchangeNotFoundException("No Exchange has the Exchange ID %s".formatted(exchangeId));
  }
}
