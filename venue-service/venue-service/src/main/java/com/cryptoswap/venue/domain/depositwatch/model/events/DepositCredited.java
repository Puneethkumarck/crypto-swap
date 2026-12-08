package com.cryptoswap.venue.domain.depositwatch.model.events;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record DepositCredited(
  UUID publicId,
  UUID exchangeId,
  String idempotencyReference,
  Asset asset,
  String transactionHash,
  CryptoAmount amount,
  Instant creditedAt) implements StateChangedEvent {

  public static DepositCredited of(DepositWatch watch) {
    return new DepositCredited(watch.publicId(), watch.exchangeId(), watch.idempotencyReference(), watch.asset(),
      watch.transactionHash(), Objects.requireNonNull(watch.creditedAmount(), "a credited watch has its amount"),
      Objects.requireNonNull(watch.creditedAt(), "a credited watch has its time"));
  }
}
