package com.cryptoswap.venue.domain.exceptions;

// Marks a transient failure that may succeed when tried again. A message whose processing throws
// one is redelivered within the consumer's bounded retries; any other failure dead-letters it.
public interface RetryableException {
}
