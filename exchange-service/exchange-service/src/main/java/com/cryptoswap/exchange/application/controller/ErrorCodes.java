package com.cryptoswap.exchange.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// Every error code exchange-service answers with, CSW-EXC-NNNN (ADR-0010); each names one kind of
// failure and is never reused.
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  private static final String PREFIX = "CSW-EXC-";
  private static final int MAX = 9999;

  // A parameter is missing or malformed.
  public static final String INVALID_REQUEST = code(1);
  // The path is outside the admitted routes (ADR-0012, ADR-0017).
  public static final String NOT_ADMITTED = code(2);
  // No route under the admitted paths matches.
  public static final String ROUTE_NOT_FOUND = code(3);
  // The route exists but not for this HTTP method.
  public static final String METHOD_NOT_ALLOWED = code(4);
  // Any other request Spring MVC refuses with a 4xx status.
  public static final String REQUEST_NOT_SERVED = code(5);
  // An Asset outside BTC, ETH, USDT and USDC.
  public static final String UNKNOWN_ASSET = code(6);
  // The same Asset on both sides of a pair.
  public static final String UNSUPPORTED_PAIR = code(7);
  // The amount is not a positive plain decimal.
  public static final String INVALID_AMOUNT = code(8);
  // The amount has more decimal places than its Asset allows.
  public static final String TOO_MANY_DECIMALS = code(9);
  // The amount to send is below the pair's minimum.
  public static final String BELOW_MINIMUM = code(10);
  // The amount to send is above the pair's maximum.
  public static final String ABOVE_MAXIMUM = code(11);
  // The Venue gave no usable terms now; the caller may retry later (ADR-0019).
  public static final String VENUE_UNAVAILABLE = code(12);
  // The caller accepts no representation the route can write; the error itself is still JSON.
  public static final String NOT_ACCEPTABLE = code(13);
  // 14 is retired: it was venue-service's 4xx answered 400. ADR-0019 makes that a sanitised 500
  // (INTERNAL_ERROR), and the number is never given to another kind of failure.
  public static final String INTERNAL_ERROR = code(500);

  static String code(int number) {
    if (number < 0 || number > MAX) {
      throw new IllegalArgumentException("An error code number is 0 to %d, got %d".formatted(MAX, number));
    }
    return PREFIX + "%04d".formatted(number);
  }
}
