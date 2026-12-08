package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class ActionLinkNotWantedException extends RuntimeException {

  private ActionLinkNotWantedException(String message) {
    super(message);
  }

  public static ActionLinkNotWantedException of(UUID exchangeId) {
    return new ActionLinkNotWantedException("Exchange %s waits for no answer from the Guest".formatted(exchangeId));
  }
}
