package com.cryptoswap.custody.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolCapacities;
import com.cryptoswap.custody.domain.depositaddress.model.core.ReservationTimings;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class DepositAddressFixtures {

  public static final Instant ISSUED_AT = Instant.parse("2026-11-30T10:00:00Z");
  public static final Instant ASSIGNED_AT = Instant.parse("2026-11-30T10:05:00Z");
  public static final Clock ISSUE_CLOCK = Clock.fixed(ISSUED_AT, ZoneOffset.UTC);
  public static final Clock ASSIGN_CLOCK = Clock.fixed(ASSIGNED_AT, ZoneOffset.UTC);

  public static final UUID SOME_EXCHANGE_ID = UUID.fromString("6f1c1b0e-8d0e-4a8a-9a57-3f6b1e2c4d5a");
  public static final UUID OTHER_EXCHANGE_ID = UUID.fromString("0b8f7e2d-4c3a-4f1e-8b6d-2a9c7e5f1d3b");

  public static final PoolCapacities SOME_CAPACITIES = new PoolCapacities(Map.of(
    Asset.BTC, 2, Asset.ETH, 3, Asset.USDT_ERC20, 3, Asset.USDC_ERC20, 3));

  public static final Duration CLAIM = Duration.ofSeconds(15);
  public static final Duration POLL_INTERVAL = Duration.ofMillis(100);
  public static final ReservationTimings SOME_TIMINGS = new ReservationTimings(CLAIM, POLL_INTERVAL);

  public static DepositAddress freeAddress(Asset asset, String address) {
    return DepositAddress.createNew(asset, address, ISSUE_CLOCK);
  }

  public static DepositAddress heldAddress(Asset asset, String address, UUID exchangeId) {
    return freeAddress(asset, address).assignTo(exchangeId, ASSIGN_CLOCK);
  }

  // Claimed at ASSIGNED_AT, so the claim is live on ASSIGN_CLOCK.
  public static DepositAddress reservedSlot(Asset asset, UUID exchangeId) {
    return DepositAddress.reserveFor(asset, exchangeId, ASSIGN_CLOCK, CLAIM);
  }

  // Claimed at ISSUED_AT, so the claim has ended by ASSIGN_CLOCK: the request that made it died.
  public static DepositAddress abandonedSlot(Asset asset, UUID exchangeId) {
    return DepositAddress.reserveFor(asset, exchangeId, ISSUE_CLOCK, CLAIM);
  }
}
