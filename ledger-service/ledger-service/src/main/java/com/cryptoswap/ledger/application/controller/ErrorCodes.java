package com.cryptoswap.ledger.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// Every error code ledger-service answers with; each names one kind of failure.
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  private static final String PREFIX = "CSW-LED-";
  private static final int MAX = 9999;

  // The request breaks the contract: a parameter or field is missing or invalid, or the body cannot be read.
  public static final String INVALID_REQUEST = code(1);
  // The path is outside the admitted routes (ADR-0017).
  public static final String NOT_ADMITTED = code(2);
  // No route under the admitted paths matches.
  public static final String ROUTE_NOT_FOUND = code(3);
  // The route exists but not for this HTTP method.
  public static final String METHOD_NOT_ALLOWED = code(4);
  // The route does not take this content type.
  public static final String UNSUPPORTED_MEDIA_TYPE = code(5);
  // Any other request Spring MVC refuses with a 4xx status.
  public static final String REQUEST_NOT_SERVED = code(6);
  public static final String INTERNAL_ERROR = code(500);

  static String code(int number) {
    if (number < 0 || number > MAX) {
      throw new IllegalArgumentException("An error code number is 0 to %d, got %d".formatted(MAX, number));
    }
    return PREFIX + "%04d".formatted(number);
  }
}
