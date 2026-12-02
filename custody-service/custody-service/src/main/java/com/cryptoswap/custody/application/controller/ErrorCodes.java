package com.cryptoswap.custody.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// One code per kind of failure; a code is never reused.
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  public static final String INVALID_REQUEST = code(1);
  public static final String DEPOSIT_ADDRESS_POOL_EMPTY = code(2);
  public static final String EXCHANGE_HOLDS_ANOTHER_ASSET = code(3);
  public static final String INTERNAL_ERROR = code(4);
  public static final String ROUTE_NOT_SUPPORTED = code(5);
  // ADR-0019: the custody vendor is unavailable; answered 503, and the caller may retry.
  public static final String CUSTODY_VENDOR_UNAVAILABLE = code(6);
  // ADR-0012: a custody vendor webhook without a valid signature; answered 401.
  public static final String WEBHOOK_SIGNATURE_INVALID = code(7);
  // A change that lost the race on its record's version; answered 409, and the caller may retry.
  public static final String CHANGED_CONCURRENTLY = code(8);

  static String code(int number) {
    if (number < 1 || number > 9999) {
      throw new IllegalArgumentException("An error code number is 1 to 9999, not " + number);
    }
    return "CSW-CUS-%04d".formatted(number);
  }
}
