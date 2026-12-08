package com.cryptoswap.compliance.domain.screening.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Builder(toBuilder = true, access = PACKAGE)
public record AddressScreening(
  UUID id,
  UUID publicId,
  UUID exchangeId,
  Asset asset,
  String address,
  ScreeningResult result,
  Decision decision,
  Instant screenedAt) {

  public AddressScreening {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(screenedAt, "screenedAt");
  }

  public static AddressScreening createNew(UUID exchangeId, Asset asset, String address, ScreeningResult result,
    Decision decision, Instant screenedAt) {
    return AddressScreening.builder()
      .id(UuidCreator.getTimeBased())
      .publicId(UuidCreator.getTimeBased())
      .exchangeId(exchangeId)
      .asset(asset)
      .address(address)
      .result(result)
      .decision(decision)
      .screenedAt(screenedAt)
      .build();
  }
}
