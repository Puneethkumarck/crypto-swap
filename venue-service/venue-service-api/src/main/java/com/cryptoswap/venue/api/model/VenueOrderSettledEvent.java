package com.cryptoswap.venue.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The one result of a PlaceVenueOrderCommand, published by venue-service on
// VenueTopics.VENUE_ORDER_STATUS_NOTIFICATIONS through its outbox, keyed by the Exchange ID (ADR-0014).
// venueOrderId is venue-service's public ID of the order, which is also the client order ID the Venue
// was given. amount is what was asked to be sold.
// COMPLETED: the Venue reports the order final. venueOrderReference is the Venue's order ID; sold and
// unfilled (amount less sold) are in sendAsset; proceeds (gross, before the fee) and venueFee are in
// receiveAsset; price is proceeds per unit sold, a decimal string, absent when nothing was sold. An
// unfilled remainder is for exchange-service to re-price with a new order.
// FAILED: nothing was placed, and failureReason says why.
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
  Instant settledAt) {
}
