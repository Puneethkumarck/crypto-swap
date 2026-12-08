package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.estimate.model.core.Pair;

public class CreationPausedException extends RuntimeException {

  private CreationPausedException(String message) {
    super(message);
  }

  public static CreationPausedException forPair(Pair pair) {
    return new CreationPausedException(
      "Creation of new Exchanges is paused for %s; try again later".formatted(pair));
  }
}
