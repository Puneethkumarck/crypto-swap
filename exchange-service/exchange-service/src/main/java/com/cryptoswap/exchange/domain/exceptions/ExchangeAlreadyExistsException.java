package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class ExchangeAlreadyExistsException extends RuntimeException {

  private ExchangeAlreadyExistsException(String message, Throwable cause) {
    super(message, cause);
  }

  public static ExchangeAlreadyExistsException of(UUID exchangeId, Throwable cause) {
    return new ExchangeAlreadyExistsException("Exchange %s is already recorded".formatted(exchangeId), cause);
  }
}
