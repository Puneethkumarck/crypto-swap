package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public class ExchangeWorkflowUnavailableException extends RuntimeException implements RetryableException {

  private ExchangeWorkflowUnavailableException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static ExchangeWorkflowUnavailableException of(UUID exchangeId, @Nullable Throwable cause) {
    return new ExchangeWorkflowUnavailableException(
      "The Workflow of Exchange %s could not be reached".formatted(exchangeId), cause);
  }
}
