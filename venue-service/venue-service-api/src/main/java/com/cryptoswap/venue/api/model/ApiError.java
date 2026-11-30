package com.cryptoswap.venue.api.model;

// The error body of every venue-service route; `code` is a CSW-VEN-NNNN error code.
public record ApiError(String code, String status, String message) {

  public static final String UNSUPPORTED_PAIR = "CSW-VEN-0001";
  public static final String UNKNOWN_ASSET = "CSW-VEN-0002";
  public static final String VENUE_UNAVAILABLE = "CSW-VEN-0003";
  public static final String INVALID_REQUEST = "CSW-VEN-0004";
  public static final String INTERNAL_ERROR = "CSW-VEN-0500";
}
