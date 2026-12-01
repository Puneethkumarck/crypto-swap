package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;

// The amount to send is below the pair's minimum.
public class BelowMinimumException extends RuntimeException {

  private BelowMinimumException(String message) {
    super(message);
  }

  public static BelowMinimumException of(CryptoAmount minimum) {
    return new BelowMinimumException("The amount to send is below the minimum of %s".formatted(minimum));
  }
}
