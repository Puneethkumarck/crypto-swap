package com.cryptoswap.custody.client;

import feign.FeignException;

// custody-service could not reach its custody vendor (503, CSW-CUS-0006). The request changed
// nothing that a repeat would not find, so the caller may retry it (ADR-0019).
public class CustodyServiceUnavailableException extends RuntimeException {

  public CustodyServiceUnavailableException(FeignException cause) {
    super("custody-service answered %s: its custody vendor is unavailable"
      .formatted(CustodyServiceErrorCodes.CUSTODY_VENDOR_UNAVAILABLE), cause);
  }
}
