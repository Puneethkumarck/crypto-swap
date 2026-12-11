package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record DepositAddressCooldown(
  Instant endsAt,
  @Nullable Instant releasedAt,
  @Nullable String heldBy,
  @Nullable Instant heldAt) {

  public DepositAddressCooldown {
    Objects.requireNonNull(endsAt, "endsAt");
    if ((heldBy == null) != (heldAt == null)) {
      throw new IllegalArgumentException("A transfer keeping the address and its time come together");
    }
    if (releasedAt != null && heldBy != null) {
      throw new IllegalArgumentException("A Deposit Address is released or kept, never both");
    }
  }

  public static DepositAddressCooldown endingAt(Instant endsAt) {
    return new DepositAddressCooldown(endsAt.truncatedTo(ChronoUnit.MICROS), null, null, null);
  }

  public DepositAddressCooldown restartedUntil(Instant later) {
    return new DepositAddressCooldown(later.truncatedTo(ChronoUnit.MICROS), releasedAt, heldBy, heldAt);
  }

  public DepositAddressCooldown released(Instant at) {
    return new DepositAddressCooldown(endsAt, at.truncatedTo(ChronoUnit.MICROS), null, null);
  }

  public DepositAddressCooldown heldBy(String transferId, Instant at) {
    return new DepositAddressCooldown(endsAt, null, Objects.requireNonNull(transferId, "transferId"),
      at.truncatedTo(ChronoUnit.MICROS));
  }

  public boolean isReleased() {
    return releasedAt != null;
  }

  public boolean isHeld() {
    return heldBy != null;
  }
}
