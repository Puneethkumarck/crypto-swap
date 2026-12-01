package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.time.Duration;
import java.util.UUID;

// A request stopped waiting for a concurrent assignment of the same Exchange. It cannot happen
// while the claim outlasts the vendor call, so it is answered as a sanitised 500.
public class DepositAddressWaitException extends InternalException {

  private DepositAddressWaitException(String message) {
    super(message);
  }

  private DepositAddressWaitException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DepositAddressWaitException gaveUp(UUID exchangeId, Asset asset, Duration waited) {
    return new DepositAddressWaitException("Gave up waiting for the %s Deposit Address of Exchange %s after %s"
      .formatted(asset, exchangeId, waited));
  }

  public static DepositAddressWaitException interrupted(InterruptedException cause) {
    return new DepositAddressWaitException("Interrupted while waiting for a concurrent assignment", cause);
  }
}
