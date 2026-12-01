package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchStatus;
import java.util.UUID;

// A deposit watch was asked to change in a way its status does not allow.
public class DepositWatchTransitionException extends RuntimeException {

  private DepositWatchTransitionException(String message) {
    super(message);
  }

  public static DepositWatchTransitionException notWatching(UUID watchId, DepositWatchStatus status) {
    return new DepositWatchTransitionException("Deposit watch %s is %s, not WATCHING".formatted(watchId, status));
  }
}
