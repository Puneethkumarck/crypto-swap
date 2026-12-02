package com.cryptoswap.venue.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class DepositWatchContractFixtures {

  public static final UUID SOME_DEPOSIT_WATCH_ID = UUID.fromString("2e7b4c90-1d3f-4a5b-8c6d-9e0f1a2b3c4d");
  public static final Instant SOME_CREDITED_AT = Instant.parse("2026-12-02T12:30:00Z");

  // A watch request for a new Exchange and a new transaction of the Asset, so tests sharing a broker
  // and a database never see each other's records. A Bitcoin hash has no 0x.
  public static WatchDepositCommand aNewWatchDepositCommand(Asset asset) {
    var exchangeId = UUID.randomUUID();
    var digits = UUID.randomUUID().toString().replace("-", "").repeat(2);
    var hash = asset == Asset.BTC ? digits : "0x" + digits;
    return new WatchDepositCommand(exchangeId, "sweep-" + exchangeId, asset, hash);
  }

  // venue-service's report that the Venue credited the amount of the deposit the request watched.
  public static DepositCreditedEvent creditedFor(WatchDepositCommand command, String amount) {
    return new DepositCreditedEvent(SOME_DEPOSIT_WATCH_ID, command.exchangeId(), command.idempotencyReference(),
      command.asset(), command.transactionHash(), new CryptoAmountResponse(amount, command.asset()),
      SOME_CREDITED_AT);
  }
}
