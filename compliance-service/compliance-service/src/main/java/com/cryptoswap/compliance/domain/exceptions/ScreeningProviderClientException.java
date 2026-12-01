package com.cryptoswap.compliance.domain.exceptions;

// The screening provider refused a request built from our own configuration (credentials, URL) with a 4xx other
// than a rate limit or a ban. It is not a screening result: nothing is recorded, and the service answers a
// sanitised 500 (ADR-0019).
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
