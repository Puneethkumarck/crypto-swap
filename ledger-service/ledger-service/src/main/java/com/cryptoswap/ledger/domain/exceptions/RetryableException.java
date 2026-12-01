package com.cryptoswap.ledger.domain.exceptions;

// Marks a fault that can succeed when tried again; a consumer lets the binder retry it. An interface cannot appear
// in a catch: catch RuntimeException and test instanceof RetryableException.
public interface RetryableException {
}
