package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

// custody-service, compliance-service or ledger-service refused a call with a 4xx, or answered something
// that cannot be used. The caller's input was checked first, so it is our fault: a sanitised 500 (ADR-0019).
// The compliance-service and ledger-service adapters (#36, #115) answer here only a 4xx or an answer about another
// Exchange; any other answer they cannot use is DependencyUnavailableException, as ADR-0019 says.
public class DependencyRefusedException extends InternalException {

  private DependencyRefusedException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static DependencyRefusedException refused(String service, int status, @Nullable String code,
    Throwable cause) {
    return new DependencyRefusedException("%s refused the call with %d%s".formatted(service, status,
      code == null ? "" : " " + code), cause);
  }

  public static DependencyRefusedException unusableAnswer(String service, String reason,
    @Nullable Throwable cause) {
    return new DependencyRefusedException("%s gave an answer that cannot be used: %s".formatted(service, reason),
      cause);
  }
}
