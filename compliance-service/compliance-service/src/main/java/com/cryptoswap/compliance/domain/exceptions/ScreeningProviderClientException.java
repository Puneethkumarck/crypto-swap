package com.cryptoswap.compliance.domain.exceptions;

public final class ScreeningProviderClientException extends InternalException {

  private static final long serialVersionUID = 1L;

  private ScreeningProviderClientException(String message, Throwable cause) {
    super(message, cause);
  }

  public static ScreeningProviderClientException refused(int providerStatus, Throwable cause) {
    return new ScreeningProviderClientException(
      "The screening provider refused the request with %d".formatted(providerStatus), cause);
  }
}
