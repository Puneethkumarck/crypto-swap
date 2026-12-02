package com.cryptoswap.venue.domain.exceptions;

import java.util.UUID;

// A step of a withdrawal named one that is not recorded. A withdrawal is recorded before any step
// runs, so this is a fault of ours, and the request is dead-lettered.
public class WithdrawalNotFoundException extends RuntimeException {

  private WithdrawalNotFoundException(String message) {
    super(message);
  }

  public static WithdrawalNotFoundException of(UUID publicId) {
    return new WithdrawalNotFoundException("No withdrawal %s is recorded".formatted(publicId));
  }
}
