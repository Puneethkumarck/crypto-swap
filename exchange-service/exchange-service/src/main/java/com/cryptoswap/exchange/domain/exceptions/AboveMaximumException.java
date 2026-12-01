package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;

// The amount to send is above the pair's maximum.
public class AboveMaximumException extends RuntimeException {

  private AboveMaximumException(String message) {
    super(message);
  }

  public static AboveMaximumException of(CryptoAmount maximum) {
    return new AboveMaximumException("The amount to send is above the maximum of %s".formatted(maximum));
  }
}
