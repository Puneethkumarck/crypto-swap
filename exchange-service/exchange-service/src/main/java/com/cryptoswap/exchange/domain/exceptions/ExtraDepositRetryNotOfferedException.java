package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;

public class ExtraDepositRetryNotOfferedException extends RuntimeException {

  private ExtraDepositRetryNotOfferedException(String message) {
    super(message);
  }

  public static ExtraDepositRetryNotOfferedException of(ExtraDeposit deposit) {
    return new ExtraDepositRetryNotOfferedException("Extra deposit %s offers no retry in status %s"
      .formatted(deposit.publicId(), deposit.getCurrentState()));
  }
}
