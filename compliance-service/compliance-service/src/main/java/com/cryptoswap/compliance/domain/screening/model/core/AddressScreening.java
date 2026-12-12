package com.cryptoswap.compliance.domain.screening.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true, access = PACKAGE)
public record AddressScreening(
  UUID id,
  UUID publicId,
  @Nullable UUID exchangeId,
  @Nullable UUID unassignedDepositId,
  @Nullable String reference,
  Asset asset,
  String address,
  ScreeningResult result,
  Decision decision,
  Instant screenedAt) {

  public AddressScreening {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    new ScreeningSubject(exchangeId, unassignedDepositId);
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(address, "address");
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(screenedAt, "screenedAt");
  }

  public static AddressScreening createNew(String reference, ScreeningSubject subject, Asset asset,
    String address, ScreeningResult result, Decision decision, Instant screenedAt) {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(subject, "subject");
    return AddressScreening.builder()
      .id(UuidCreator.getTimeBased())
      .publicId(UuidCreator.getTimeBased())
      .exchangeId(subject.exchangeId())
      .unassignedDepositId(subject.unassignedDepositId())
      .reference(reference)
      .asset(asset)
      .address(address)
      .result(result)
      .decision(decision)
      .screenedAt(screenedAt)
      .build();
  }

  public ScreeningSubject subject() {
    return new ScreeningSubject(exchangeId, unassignedDepositId);
  }

  public boolean screens(ScreeningSubject otherSubject, Asset otherAsset, String otherAddress) {
    return Objects.equals(exchangeId, otherSubject.exchangeId())
      && Objects.equals(unassignedDepositId, otherSubject.unassignedDepositId())
      && asset == otherAsset && address.equals(otherAddress);
  }
}
