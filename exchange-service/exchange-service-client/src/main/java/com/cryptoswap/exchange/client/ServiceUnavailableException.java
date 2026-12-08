package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApiError;

public class ServiceUnavailableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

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
