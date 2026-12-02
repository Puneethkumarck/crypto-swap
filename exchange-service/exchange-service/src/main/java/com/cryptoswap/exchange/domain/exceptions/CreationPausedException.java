package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.estimate.model.core.Pair;

// An operator paused the creation of new Exchanges for the pair, or for all pairs (#3, story 81).
public class CreationPausedException extends RuntimeException {

  private CreationPausedException(String message) {
    super(message);
  }

  public static CreationPausedException forPair(Pair pair) {
    return new CreationPausedException(
      "Creation of new Exchanges is paused for %s; try again later".formatted(pair));
  }
}
