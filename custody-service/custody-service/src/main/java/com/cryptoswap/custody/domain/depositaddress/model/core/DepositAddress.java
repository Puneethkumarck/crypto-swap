package com.cryptoswap.custody.domain.depositaddress.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.DepositAddressTransitionException;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One slot of an Asset's pool (ADR-0004). Reserved: an Exchange and a claim, no address yet,
// while a request asks the custody vendor for one. Free: an address no Exchange holds. Held: an
// address and its Exchange. A reservation whose claim has ended is abandoned and may be claimed
// again. A held address is released back to free when its Exchange is done with it.
@Builder(toBuilder = true, access = PACKAGE)
public record DepositAddress(
  UUID id,
  Asset asset,
  @Nullable String address,
  @Nullable UUID exchangeId,
  @Nullable Instant claimedUntil,
  @Nullable Instant issuedAt,
  @Nullable Instant assignedAt,
  @Nullable Long version) {

  public static DepositAddress createNew(Asset asset, String address, Clock clock) {
    return new DepositAddress(UuidCreator.getTimeOrderedEpoch(), asset, address, null, null, clock.instant(), null,
      null);
  }

  public static DepositAddress reserveFor(Asset asset, UUID exchangeId, Clock clock, Duration claim) {
    return new DepositAddress(UuidCreator.getTimeOrderedEpoch(), asset, null, exchangeId,
      clock.instant().plus(claim), null, null, null);
  }

  public boolean isHeld() {
    return exchangeId != null;
  }

  public boolean isFilled() {
    return address != null;
  }

  public boolean isReservedFor(UUID exchangeId) {
    return !isFilled() && exchangeId.equals(this.exchangeId);
  }

  public boolean isClaimedAt(Instant now) {
    return claimedUntil != null && now.isBefore(claimedUntil);
  }

  public DepositAddress assignTo(UUID exchangeId, Clock clock) {
    if (isHeld()) {
      throw DepositAddressTransitionException.alreadyHeld(id, this.exchangeId);
    }
    return toBuilder().exchangeId(exchangeId).assignedAt(clock.instant()).build();
  }

  // Claims an abandoned reservation, for its own Exchange again or for another one.
  public DepositAddress claimFor(UUID exchangeId, Clock clock, Duration claim) {
    refuseIfFilled();
    var now = clock.instant();
    if (isClaimedAt(now)) {
      throw DepositAddressTransitionException.stillClaimed(id, this.exchangeId);
    }
    return toBuilder().exchangeId(exchangeId).claimedUntil(now.plus(claim)).build();
  }

  public DepositAddress fillIn(String address, Clock clock) {
    refuseIfFilled();
    var now = clock.instant();
    return toBuilder().address(address).claimedUntil(null).issuedAt(now).assignedAt(now).build();
  }

  public boolean isHeldBy(UUID exchangeId) {
    return isFilled() && exchangeId.equals(this.exchangeId);
  }

  // Returns a held address to the pool: it names no Exchange and is free for the next assignment.
  public DepositAddress release() {
    if (!isFilled() || !isHeld()) {
      throw DepositAddressTransitionException.notHeld(id);
    }
    return toBuilder().exchangeId(null).assignedAt(null).build();
  }

  private void refuseIfFilled() {
    if (isFilled()) {
      throw DepositAddressTransitionException.alreadyFilled(id);
    }
  }
}
