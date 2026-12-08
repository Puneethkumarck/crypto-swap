package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public class ExchangeWorkflowNotStartedException extends RuntimeException implements RetryableException {

  private ExchangeWorkflowNotStartedException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static ExchangeWorkflowNotStartedException of(UUID exchangeId, @Nullable Throwable cause) {
    return new ExchangeWorkflowNotStartedException(
      "The Workflow of Exchange %s has not started".formatted(exchangeId), cause);
  }
}
