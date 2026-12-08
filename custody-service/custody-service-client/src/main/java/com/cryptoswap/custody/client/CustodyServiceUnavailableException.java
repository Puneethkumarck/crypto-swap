package com.cryptoswap.custody.client;

import feign.FeignException;

public class CustodyServiceUnavailableException extends RuntimeException {

  public CustodyServiceUnavailableException(FeignException cause) {
    super("custody-service answered %s: its custody vendor is unavailable"
      .formatted(CustodyServiceErrorCodes.CUSTODY_VENDOR_UNAVAILABLE), cause);
  }
}
