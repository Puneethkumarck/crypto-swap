package com.cryptoswap.custody.domain.exceptions;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public class DepositAddressTransitionException extends InternalException {

  private DepositAddressTransitionException(String message) {
    super(message);
  }

  public static DepositAddressTransitionException alreadyHeld(UUID depositAddressId, @Nullable UUID exchangeId) {
    return new DepositAddressTransitionException(
      "Deposit Address %s is already held by Exchange %s".formatted(depositAddressId, exchangeId));
  }

  public static DepositAddressTransitionException stillClaimed(UUID depositAddressId, @Nullable UUID exchangeId) {
    return new DepositAddressTransitionException(
      "Deposit Address slot %s is still claimed by Exchange %s".formatted(depositAddressId, exchangeId));
  }

  public static DepositAddressTransitionException alreadyFilled(UUID depositAddressId) {
    return new DepositAddressTransitionException(
      "Deposit Address slot %s already has an address".formatted(depositAddressId));
  }

  public static DepositAddressTransitionException notHeld(UUID depositAddressId) {
    return new DepositAddressTransitionException(
      "Deposit Address slot %s holds no address for an Exchange".formatted(depositAddressId));
  }
}
