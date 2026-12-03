package com.cryptoswap.ledger.api.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The result of one Posting request, published to ledger-service's Posting results topic and keyed by the
// Exchange ID, or by the Deposit Address of a request with no Exchange ID (ADR-0014). It carries the request's
// Exchange ID and Deposit Address as given. A posted request carries its Posting's ID; a refused one carries the
// reason.
public record PostingProcessedEvent(
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  PostingOutcome outcome,
  @Nullable UUID postingId,
  @Nullable RefusalReason refusalReason) {
}
