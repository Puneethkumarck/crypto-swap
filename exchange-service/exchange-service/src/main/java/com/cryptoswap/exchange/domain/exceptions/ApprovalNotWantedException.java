package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

public class ApprovalNotWantedException extends RuntimeException {

  private ApprovalNotWantedException(String message) {
    super(message);
  }

  public static ApprovalNotWantedException of(UUID exchangeId) {
    return new ApprovalNotWantedException("Exchange %s waits for no answer to a new Estimate".formatted(exchangeId));
  }
}
