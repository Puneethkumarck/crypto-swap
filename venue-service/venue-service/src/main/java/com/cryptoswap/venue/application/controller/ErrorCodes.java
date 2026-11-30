package com.cryptoswap.venue.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// venue-service's error codes, CSW-VEN-NNNN (ADR-0010). Each code names one kind of failure and is
// never reused.
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  public static final String UNSUPPORTED_PAIR = code(1);
  public static final String UNKNOWN_ASSET = code(2);
  public static final String VENUE_UNAVAILABLE = code(3);
  public static final String INVALID_REQUEST = code(4);
  public static final String INTERNAL_ERROR = code(500);

  private static final int MAX_NUMBER = 9999;

  static String code(int number) {
    if (number < 0 || number > MAX_NUMBER) {
      throw new IllegalArgumentException("An error code number is 0 to 9999, got " + number);
    }
    return "CSW-VEN-%04d".formatted(number);
  }
}
