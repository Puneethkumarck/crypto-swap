package com.cryptoswap.venue.domain.exceptions;

import java.util.UUID;

public class WithdrawalNotFoundException extends RuntimeException {

  private WithdrawalNotFoundException(String message) {
    super(message);
  }

  public static WithdrawalNotFoundException of(UUID publicId) {
    return new WithdrawalNotFoundException("No withdrawal %s is recorded".formatted(publicId));
  }
}
