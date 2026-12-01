package com.cryptoswap.compliance.domain.exceptions;

// Marks an exception that a message listener rethrows so that the message is delivered again, a bounded number of
// times, before it goes to the dead-letter topic. Every other exception sends it there at once.
public interface RetryableException {
}
