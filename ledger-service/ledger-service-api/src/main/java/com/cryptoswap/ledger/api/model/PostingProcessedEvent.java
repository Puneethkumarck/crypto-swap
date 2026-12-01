package com.cryptoswap.ledger.api.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The result of one Posting request, published to ledger-service's Posting results topic and keyed by the
// Exchange ID. A posted request carries its Posting's ID; a refused one carries the reason.
public record PostingProcessedEvent(
  UUID exchangeId,
  String reference,
  PostingOutcome outcome,
  @Nullable UUID postingId,
  @Nullable RefusalReason refusalReason) {
}
