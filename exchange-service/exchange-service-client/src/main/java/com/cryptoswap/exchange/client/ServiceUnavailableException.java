package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApiError;

// exchange-service answered 503 with its service-unavailable code: a service an Exchange's creation
// needs was unavailable, or the creation ran past its budget. The caller may retry with the same
// Idempotency-Key (ADR-0019, #80); the retry returns the Exchange if the first try recorded it. It is
// not an ExchangeServiceException, so a catch written for failures not worth retrying does not swallow it.
public class ServiceUnavailableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  // exchange-service's code for an unavailable service at creation, kept here as the client's own. The
  // business tests of exchange-service check that the two agree.
  public static final String CODE = "CSW-EXC-0020";

  private final transient ApiError error;

  ServiceUnavailableException(ApiError error, Throwable cause) {
    super("exchange-service reports a service it needs unavailable", cause);
    this.error = error;
  }

  public ApiError error() {
    return error;
  }
}
