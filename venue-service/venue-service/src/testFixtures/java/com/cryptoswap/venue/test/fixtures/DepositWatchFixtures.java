package com.cryptoswap.venue.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.StatusHistory;
import com.cryptoswap.venue.domain.depositwatch.model.events.WatchDeposit;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class DepositWatchFixtures {

  public static final Instant REQUESTED_AT = Instant.parse("2026-11-30T10:00:00Z");
  public static final Clock REQUEST_CLOCK = Clock.fixed(REQUESTED_AT, ZoneOffset.UTC);
  public static final UUID EXCHANGE_ID = UUID.fromString("0b8d3f0e-6a3c-4c41-9d2f-7c1d2a5e9f10");
  public static final String REFERENCE = "sweep-" + EXCHANGE_ID;
  // The first entry of a watch opened at REQUESTED_AT.
  public static final StatusHistory WATCHING_SINCE_REQUEST = new StatusHistory(DepositWatch.Status.WATCHING,
    REQUESTED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, null);
  public static final String TRANSACTION_HASH = "0x5c504ed432cb51138bcf09aa5e8a410dd4a1e204ef84bfed1be16dfba1b22060";

  @Builder(builderMethodName = "watchDepositBuilder", builderClassName = "WatchDepositBuilder")
  private static WatchDeposit watchDeposit(UUID exchangeId, String idempotencyReference, Asset asset,
    String transactionHash) {
    return new WatchDeposit(exchangeId, idempotencyReference, asset, transactionHash);
  }

  public static WatchDepositBuilder aWatchDeposit() {
    return watchDepositBuilder().exchangeId(EXCHANGE_ID).idempotencyReference(REFERENCE).asset(Asset.USDT)
      .transactionHash(TRANSACTION_HASH);
  }

  // A watch opened for the request at REQUESTED_AT.
  public static DepositWatch openWatch(WatchDeposit request) {
    return DepositWatch.createNew(request, REQUEST_CLOCK);
  }

  public static DepositWatch openWatch() {
    return openWatch(aWatchDeposit().build());
  }
}
