package com.cryptoswap.exchange.api.model.validator;

// The messages of the contracts' own validation rules (Coding standard, library choices).
public final class ErrorMessages {

  public static final String ONE_PAIR_OR_ALL = "send and receive must both be given, for one pair, or both left out, for all pairs";

  private ErrorMessages() {
  }
}
