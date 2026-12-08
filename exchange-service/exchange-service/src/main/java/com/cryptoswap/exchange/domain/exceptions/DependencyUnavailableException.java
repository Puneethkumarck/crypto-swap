package com.cryptoswap.exchange.domain.exceptions;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

public class DependencyUnavailableException extends RuntimeException implements RetryableException {

  private DependencyUnavailableException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static DependencyUnavailableException of(String service, int status, Throwable cause) {
    return new DependencyUnavailableException(status <= 0
      ? "%s gave no answer".formatted(service)
      : "%s answered %d".formatted(service, status), cause);
  }

  public static DependencyUnavailableException unusableAnswer(String service, String reason,
    @Nullable Throwable cause) {
    return new DependencyUnavailableException("%s gave an answer that cannot be used: %s".formatted(service, reason),
      cause);
  }

  public static DependencyUnavailableException vendorUnavailable(String service, Throwable cause) {
    return new DependencyUnavailableException("%s reports its vendor unavailable".formatted(service), cause);
  }

  public static DependencyUnavailableException noAnswerWithin(Duration budget) {
    return new DependencyUnavailableException("Creation did not finish within %s".formatted(budget), null);
  }
}
