package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

// An operator asked to reissue the action link of an Exchange that waits for no answer from the Guest (#43, 409): its
// approval is not open and it does not wait for a Refund Address.
public class ActionLinkNotWantedException extends RuntimeException {

  private ActionLinkNotWantedException(String message) {
    super(message);
  }

  public static ActionLinkNotWantedException of(UUID exchangeId) {
    return new ActionLinkNotWantedException("Exchange %s waits for no answer from the Guest".formatted(exchangeId));
  }
}
