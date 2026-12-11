package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class RecoveryNotOfferedException extends RuntimeException {

  private RecoveryNotOfferedException(String message) {
    super(message);
  }

  public static RecoveryNotOfferedException of(UUID exchangeId, Object action, Object stage) {
    return new RecoveryNotOfferedException("Exchange %s is offered no %s in %s".formatted(exchangeId, action, stage));
  }
}
