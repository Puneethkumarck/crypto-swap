package com.cryptoswap.ledger.api.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record PostingProcessedEvent(
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  PostingOutcome outcome,
  @Nullable UUID postingId,
  @Nullable RefusalReason refusalReason) {
}
