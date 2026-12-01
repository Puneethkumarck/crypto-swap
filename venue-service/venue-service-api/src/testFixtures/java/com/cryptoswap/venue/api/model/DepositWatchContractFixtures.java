package com.cryptoswap.venue.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class DepositWatchContractFixtures {

  // A watch request for a new Exchange and a new transaction of the Asset, so tests sharing a broker
  // and a database never see each other's records. A Bitcoin hash has no 0x.
  public static WatchDepositCommand aNewWatchDepositCommand(Asset asset) {
    var exchangeId = UUID.randomUUID();
    var digits = UUID.randomUUID().toString().replace("-", "").repeat(2);
    var hash = asset == Asset.BTC ? digits : "0x" + digits;
    return new WatchDepositCommand(exchangeId, "sweep-" + exchangeId, asset, hash);
  }
}
