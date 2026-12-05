package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

// A Guest's action came with an action secret that is not the Exchange's (ADR-0009, #31, 403). The message names
// neither the secret nor its hash.
public class ActionSecretRefusedException extends RuntimeException {

  private ActionSecretRefusedException(String message) {
    super(message);
  }

  public static ActionSecretRefusedException of(UUID exchangeId) {
    return new ActionSecretRefusedException(
      "The action secret does not allow acting on Exchange %s".formatted(exchangeId));
  }
}
