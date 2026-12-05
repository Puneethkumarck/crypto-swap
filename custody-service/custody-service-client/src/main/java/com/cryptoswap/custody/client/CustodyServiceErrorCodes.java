package com.cryptoswap.custody.client;

// The error codes this client acts on, kept as its own constants (ADR-0019).
public final class CustodyServiceErrorCodes {

  // custody-service's custody vendor is unavailable; answered 503, and the caller may retry.
  public static final String CUSTODY_VENDOR_UNAVAILABLE = "CSW-CUS-0006";

  // The Asset's Deposit Address pool has no address free and is at its capacity; answered 409.
  public static final String DEPOSIT_ADDRESS_POOL_EMPTY = "CSW-CUS-0002";

  private CustodyServiceErrorCodes() {
  }
}
