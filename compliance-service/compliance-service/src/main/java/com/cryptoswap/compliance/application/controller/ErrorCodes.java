package com.cryptoswap.compliance.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  private static final String PREFIX = "CSW-CMP-";
  private static final int MAX = 9999;

  public static final String INVALID_REQUEST = code(1);
  public static final String NOT_ADMITTED = code(2);
  public static final String ROUTE_NOT_FOUND = code(3);
  public static final String METHOD_NOT_ALLOWED = code(4);
  public static final String UNSUPPORTED_MEDIA_TYPE = code(5);
  public static final String REQUEST_NOT_SERVED = code(6);
  public static final String SCREENING_PROVIDER_REFUSED = code(7);
  public static final String IDEMPOTENCY_KEY_REUSED = code(8);
  public static final String INTERNAL_ERROR = code(500);

  static String code(int number) {
    if (number < 0 || number > MAX) {
      throw new IllegalArgumentException("An error code number is 0 to %d, got %d".formatted(MAX, number));
    }
    return PREFIX + "%04d".formatted(number);
  }
}
