package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ExtraDepositStep(boolean settled, @Nullable ResultWait awaited, @Nullable Instant releaseAt,
  @Nullable Instant wakeAt) {

  public static final ExtraDepositStep SETTLED = new ExtraDepositStep(true, null, null, null);
  public static final ExtraDepositStep WAITING_FOR_A_CHANGE = new ExtraDepositStep(false, null, null, null);

  public ExtraDepositStep {
    if (settled && awaited != null) {
      throw new IllegalArgumentException("A settled extra deposit waits for nothing");
    }
    if (!settled && releaseAt != null) {
      throw new IllegalArgumentException("Only a settled cooldown deposit releases the Deposit Address");
    }
    if (wakeAt != null && (settled || awaited != null)) {
      throw new IllegalArgumentException("Only an extra deposit waiting for a change wakes up at a time");
    }
  }

  public static ExtraDepositStep waitingUntil(Instant wakeAt) {
    return new ExtraDepositStep(false, null, null, wakeAt);
  }

  public static ExtraDepositStep waitingFor(ResultWait awaited) {
    return new ExtraDepositStep(false, awaited, null, null);
  }

  public static ExtraDepositStep settledReleasingAt(Instant releaseAt) {
    return new ExtraDepositStep(true, null, releaseAt, null);
  }
}
