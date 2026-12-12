package com.cryptoswap.exchange.domain.writeoff.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record WriteOffPosted(
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  PostingOutcome outcome) {

  public WriteOffPosted {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }
}
