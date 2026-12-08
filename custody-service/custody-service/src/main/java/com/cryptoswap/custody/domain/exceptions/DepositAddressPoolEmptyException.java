package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;

public class DepositAddressPoolEmptyException extends RuntimeException {

  private DepositAddressPoolEmptyException(String message) {
    super(message);
  }

  public static DepositAddressPoolEmptyException forAsset(Asset asset) {
    return new DepositAddressPoolEmptyException("The %s Deposit Address pool is empty".formatted(asset));
  }
}
