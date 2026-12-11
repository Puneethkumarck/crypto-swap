package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;

public class CooldownReviewNotOpenException extends RuntimeException {

  private CooldownReviewNotOpenException(String message) {
    super(message);
  }

  public static CooldownReviewNotOpenException of(ExtraDeposit deposit) {
    return new CooldownReviewNotOpenException("Cooldown deposit %s offers no review decision in status %s"
      .formatted(deposit.publicId(), deposit.getCurrentState()));
  }
}
