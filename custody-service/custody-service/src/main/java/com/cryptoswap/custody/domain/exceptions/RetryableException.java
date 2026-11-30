package com.cryptoswap.custody.domain.exceptions;

// Marks a transient failure that may succeed when tried again (a downstream 5xx or timeout).
public interface RetryableException {
}
