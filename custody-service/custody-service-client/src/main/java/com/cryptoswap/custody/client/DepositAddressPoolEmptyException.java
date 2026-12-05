package com.cryptoswap.custody.client;

import feign.FeignException;

// custody-service refused a Deposit Address assignment with 409 CSW-CUS-0002: the Asset's pool has no address free
// and is at its capacity. The caller may try again once an address is released.
public class DepositAddressPoolEmptyException extends RuntimeException {

  public DepositAddressPoolEmptyException(FeignException cause) {
    super("custody-service has no Deposit Address free for the Asset", cause);
  }
}
