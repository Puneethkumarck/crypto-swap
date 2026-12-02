package com.cryptoswap.exchange.domain.exchange.model.core;

// What a reported deposit means for an Exchange. Only FITS changes it; WRONG_ASSET and OTHER_TRANSFER are
// irregular deposits, which #39 sends to Verifying; the others are a redelivered, stale or late report.
public enum DepositFit {

  FITS, WRONG_ASSET, OTHER_TRANSFER, NOT_NEWER, ALREADY_CONFIRMED, NOT_AWAITED;

  public boolean isIrregular() {
    return this == WRONG_ASSET || this == OTHER_TRANSFER;
  }
}
