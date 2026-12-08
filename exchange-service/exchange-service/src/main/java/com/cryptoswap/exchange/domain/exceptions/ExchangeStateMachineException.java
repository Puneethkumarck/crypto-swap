package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;

public class ExchangeStateMachineException extends RuntimeException implements RetryableException {

  public ExchangeStateMachineException(Exchange subject, Exchange.Stage target) {
    super("Exchange %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }

  public ExchangeStateMachineException(Exchange subject, String change) {
    super("Exchange %s cannot %s in %s".formatted(subject.publicId(), change, subject.getCurrentState()));
  }
}
