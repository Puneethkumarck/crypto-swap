package com.cryptoswap.venue.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VenueOrderSettledEvent(
  UUID venueOrderId,
  UUID exchangeId,
  String idempotencyReference,
  Asset sendAsset,
  Asset receiveAsset,
  CryptoAmountResponse amount,
  VenueOrderOutcome outcome,
  @Nullable String venueOrderReference,
  @Nullable CryptoAmountResponse sold,
  @Nullable CryptoAmountResponse unfilled,
  @Nullable CryptoAmountResponse proceeds,
  @Nullable CryptoAmountResponse venueFee,
  @Nullable String price,
  @Nullable String failureReason,
  Instant settledAt,
  @Nullable CryptoAmountResponse tradableRemainder) {

  public VenueOrderSettledEvent(UUID venueOrderId, UUID exchangeId, String idempotencyReference, Asset sendAsset,
    Asset receiveAsset, CryptoAmountResponse amount, VenueOrderOutcome outcome, @Nullable String venueOrderReference,
    @Nullable CryptoAmountResponse sold, @Nullable CryptoAmountResponse unfilled,
    @Nullable CryptoAmountResponse proceeds, @Nullable CryptoAmountResponse venueFee, @Nullable String price,
    @Nullable String failureReason, Instant settledAt) {
    this(venueOrderId, exchangeId, idempotencyReference, sendAsset, receiveAsset, amount, outcome, venueOrderReference,
      sold, unfilled, proceeds, venueFee, price, failureReason, settledAt, null);
  }
}
