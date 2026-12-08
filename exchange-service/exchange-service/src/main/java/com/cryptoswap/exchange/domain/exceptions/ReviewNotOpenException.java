package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class ReviewNotOpenException extends RuntimeException {

  private ReviewNotOpenException(String message) {
    super(message);
  }

  public static ReviewNotOpenException of(UUID exchangeId) {
    return new ReviewNotOpenException("Exchange %s is not held for a review".formatted(exchangeId));
  }
}
