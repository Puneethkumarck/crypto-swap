package com.cryptoswap.exchange.domain.exceptions;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

// A crypto-swap service a request needs (creation, or an Ops Console read, #36) could not be reached, timed
// out, answered 5xx, gave an answer that cannot be used or reported its own vendor unavailable, or creation ran
// past its budget. The caller may retry, a Guest with the same Idempotency-Key (ADR-0019, #80). It is not an
// InternalException, which always answers 500.
public class DependencyUnavailableException extends RuntimeException implements RetryableException {

  private DependencyUnavailableException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static DependencyUnavailableException of(String service, int status, Throwable cause) {
    return new DependencyUnavailableException(status <= 0
      ? "%s gave no answer".formatted(service)
      : "%s answered %d".formatted(service, status), cause);
  }

  // An answer that cannot be used, such as a body that is not JSON or lacks a field, is the called service being
  // unavailable (ADR-0019).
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
