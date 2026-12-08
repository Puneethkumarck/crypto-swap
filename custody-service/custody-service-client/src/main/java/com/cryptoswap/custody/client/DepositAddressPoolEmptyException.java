package com.cryptoswap.custody.client;

import feign.FeignException;

public class DepositAddressPoolEmptyException extends RuntimeException {

  public DepositAddressPoolEmptyException(FeignException cause) {
    super("custody-service has no Deposit Address free for the Asset", cause);
  }
}
