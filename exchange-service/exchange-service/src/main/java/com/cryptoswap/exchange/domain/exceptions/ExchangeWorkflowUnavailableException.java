package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An Exchange's Workflow could not be reached because Temporal did not answer or refused the call. Retryable:
// another delivery may find Temporal back (ADR-0014).
public class ExchangeWorkflowUnavailableException extends RuntimeException implements RetryableException {

  private ExchangeWorkflowUnavailableException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static ExchangeWorkflowUnavailableException of(UUID exchangeId, @Nullable Throwable cause) {
    return new ExchangeWorkflowUnavailableException(
      "The Workflow of Exchange %s could not be reached".formatted(exchangeId), cause);
  }
}
