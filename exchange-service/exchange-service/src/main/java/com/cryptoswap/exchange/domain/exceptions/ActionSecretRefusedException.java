package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class ActionSecretRefusedException extends RuntimeException {

  private ActionSecretRefusedException(String message) {
    super(message);
  }

  public static ActionSecretRefusedException of(UUID exchangeId) {
    return new ActionSecretRefusedException(
      "The action secret does not allow acting on Exchange %s".formatted(exchangeId));
  }
}
