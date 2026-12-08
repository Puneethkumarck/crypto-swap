package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;

// An Exchange was asked for a Stage change its table does not list. Retryable, as the Architecture
// standard has it: a change that arrives out of order may be allowed once another lands.
public class ExchangeStateMachineException extends RuntimeException implements RetryableException {

  public ExchangeStateMachineException(Exchange subject, Exchange.Stage target) {
    super("Exchange %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }

  // A change that moves no Stage, asked for out of order, such as the Deposit Address release before its cooldown
  // ends (#33).
  public ExchangeStateMachineException(Exchange subject, String change) {
    super("Exchange %s cannot %s in %s".formatted(subject.publicId(), change, subject.getCurrentState()));
  }
}
