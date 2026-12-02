package com.cryptoswap.compliance.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// Every error code compliance-service answers with; each names one kind of failure.
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

  private static final String PREFIX = "CSW-CMP-";
  private static final int MAX = 9999;

  // The request body breaks the contract: a field is missing or invalid, or the body cannot be read.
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
  // The screening provider refused a request built from our own configuration; answered as a sanitised 500
  // (ADR-0019).
  public static final String SCREENING_PROVIDER_REFUSED = code(7);
  // An idempotency key on record for another review decision or KYC document link of the Exchange; answered 422.
  public static final String IDEMPOTENCY_KEY_REUSED = code(8);
  public static final String INTERNAL_ERROR = code(500);

  static String code(int number) {
    if (number < 0 || number > MAX) {
      throw new IllegalArgumentException("An error code number is 0 to %d, got %d".formatted(MAX, number));
    }
    return PREFIX + "%04d".formatted(number);
  }
}
