package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// The cooldown an Exchange keeps its Deposit Address through once it is finished with it (ADR-0004, #33): when it
// ends, and once settled, either when the release was requested of custody-service (ADR-0029: requested, not done) or
// which transfer seen on the address keeps it for an operator, and since when. Never both. Times are kept to the
// microsecond a database column holds.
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

  // A cooldown that ends at the given time.
  public static DepositAddressCooldown endingAt(Instant endsAt) {
    return new DepositAddressCooldown(endsAt.truncatedTo(ChronoUnit.MICROS), null, null, null);
  }

  // The release was requested at the given time.
  public DepositAddressCooldown released(Instant at) {
    return new DepositAddressCooldown(endsAt, at.truncatedTo(ChronoUnit.MICROS), null, null);
  }

  // The given transfer keeps the address, from the given time.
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
