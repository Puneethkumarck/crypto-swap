package com.cryptoswap.venue.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The one result of a WithdrawCommand, published by venue-service on
// VenueTopics.WITHDRAWAL_STATUS_NOTIFICATIONS through its outbox, keyed by the Exchange ID
// (ADR-0014). withdrawalId is venue-service's public ID of the withdrawal, which is also the
// withdrawOrderId the Venue was given. amount is what was asked to be withdrawn, to address.
// COMPLETED: the Venue reports the withdrawal confirmed. venueWithdrawalReference is the Venue's
// withdrawal ID, transactionHash the chain's transaction, and fee the Venue's fee in the withdrawn
// Asset, as the Venue reports it, rounded up to the Asset's decimals.
// FAILED: the Venue refused the withdrawal, or reports it cancelled, rejected or failed, and
// failureReason says which. venueWithdrawalReference is set when the Venue had accepted it.
public record WithdrawalSettledEvent(
  UUID withdrawalId,
  UUID exchangeId,
  String idempotencyReference,
  CryptoAmountResponse amount,
  String address,
  WithdrawalOutcome outcome,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable CryptoAmountResponse fee,
  @Nullable String failureReason,
  Instant settledAt) {
}
