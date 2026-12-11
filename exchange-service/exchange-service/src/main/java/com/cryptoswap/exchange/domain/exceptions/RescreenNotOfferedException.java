package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;

public class RescreenNotOfferedException extends RuntimeException {

  private RescreenNotOfferedException(String message) {
    super(message);
  }

  public static RescreenNotOfferedException of(ExtraDeposit deposit) {
    return new RescreenNotOfferedException("Cooldown deposit %s offers no re-screen in status %s"
      .formatted(deposit.publicId(), deposit.getCurrentState()));
  }
}
