package com.cryptoswap.compliance.domain.screening.model.core;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Builder(toBuilder = true)
public record AddressScreening(
  UUID id,
  UUID exchangeId,
  Asset asset,
  String address,
  ScreeningResult result,
  Decision decision,
  Instant screenedAt) {

  public AddressScreening {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(screenedAt, "screenedAt");
  }

  // A new entry of the compliance record, with a time-based id of its own.
  public static AddressScreening record(UUID exchangeId, Asset asset, String address, ScreeningResult result,
    Decision decision, Instant screenedAt) {
    return new AddressScreening(UuidCreator.getTimeBased(), exchangeId, asset, address, result, decision,
      screenedAt);
  }
}
