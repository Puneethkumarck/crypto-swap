package com.cryptoswap.custody.client;

// The error codes this client acts on, kept as its own constants (ADR-0019).
public final class CustodyServiceErrorCodes {

  // custody-service's custody vendor is unavailable; answered 503, and the caller may retry.
  public static final String CUSTODY_VENDOR_UNAVAILABLE = "CSW-CUS-0006";

  private CustodyServiceErrorCodes() {
  }
}
