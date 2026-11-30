package com.cryptoswap.custody.domain.depositaddress.model;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An address the custody vendor issued for one Asset. It is free while no Exchange holds it.
@Builder(toBuilder = true, access = PACKAGE)
public record DepositAddress(
  UUID id,
  Asset asset,
  String address,
  @Nullable UUID exchangeId,
  Instant issuedAt,
  @Nullable Instant assignedAt,
  @Nullable Long version) {

  public static DepositAddress issue(Asset asset, String address, Clock clock) {
    return new DepositAddress(UuidCreator.getTimeOrderedEpoch(), asset, address, null, clock.instant(), null, null);
  }

  public boolean isHeld() {
    return exchangeId != null;
  }

  public boolean isHeldBy(UUID exchangeId) {
    return Objects.equals(this.exchangeId, exchangeId);
  }

  public DepositAddress assignTo(UUID exchangeId, Clock clock) {
    if (isHeld()) {
      throw new IllegalStateException(
        "Deposit Address %s is already held by Exchange %s".formatted(id, this.exchangeId));
    }
    return toBuilder().exchangeId(exchangeId).assignedAt(clock.instant()).build();
  }
}
