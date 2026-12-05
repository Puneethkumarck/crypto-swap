package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.common.model.Asset;

// custody-service has no Deposit Address free for the send Asset (CSW-CUS-0002); the Guest may try again later (#46).
public class DepositAddressPoolEmptyException extends RuntimeException {

  private DepositAddressPoolEmptyException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DepositAddressPoolEmptyException forAsset(Asset asset, Throwable cause) {
    return new DepositAddressPoolEmptyException(
      "No Deposit Address for %s is free right now; try again later".formatted(asset), cause);
  }
}
