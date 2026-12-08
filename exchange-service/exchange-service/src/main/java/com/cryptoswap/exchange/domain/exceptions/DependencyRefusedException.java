package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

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
