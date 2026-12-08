package com.cryptoswap.ledger.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  private static final String PREFIX = "CSW-LED-";
  private static final int MAX = 9999;

  public static final String INVALID_REQUEST = code(1);
  public static final String NOT_ADMITTED = code(2);
  public static final String ROUTE_NOT_FOUND = code(3);
  public static final String METHOD_NOT_ALLOWED = code(4);
  public static final String UNSUPPORTED_MEDIA_TYPE = code(5);
  public static final String REQUEST_NOT_SERVED = code(6);
  public static final String INTERNAL_ERROR = code(500);

  static String code(int number) {
    if (number < 0 || number > MAX) {
      throw new IllegalArgumentException("An error code number is 0 to %d, got %d".formatted(MAX, number));
    }
    return PREFIX + "%04d".formatted(number);
  }
}
