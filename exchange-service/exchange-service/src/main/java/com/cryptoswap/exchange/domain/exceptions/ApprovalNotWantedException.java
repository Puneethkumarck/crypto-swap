package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;

// An answer was given to an Exchange that waits for none: it is not in Awaiting Approval, it already holds an answer,
// or the answer's deadline passed (#32, 409).
public class ApprovalNotWantedException extends RuntimeException {

  private ApprovalNotWantedException(String message) {
    super(message);
  }

  public static ApprovalNotWantedException of(UUID exchangeId) {
    return new ApprovalNotWantedException("Exchange %s waits for no answer to a new Estimate".formatted(exchangeId));
  }
}
