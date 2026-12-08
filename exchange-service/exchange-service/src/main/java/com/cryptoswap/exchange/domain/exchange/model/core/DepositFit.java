package com.cryptoswap.exchange.domain.exchange.model.core;

public enum DepositFit {

  FITS, WRONG_ASSET, OTHER_TRANSFER, NOT_NEWER, ALREADY_CONFIRMED, NOT_AWAITED;

  public boolean isIrregular() {
    return this == WRONG_ASSET || this == OTHER_TRANSFER;
  }
}
