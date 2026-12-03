package com.cryptoswap.exchange.domain.exchange.model.ledger;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

// One Posting of an Exchange as ledger-service recorded it, read for the Ops Console (#36).
public record Posting(UUID postingId, String reference, String description, Instant postedAt,
  List<PostingEntry> entries) {

  public Posting {
    Objects.requireNonNull(postingId, "postingId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(postedAt, "postedAt");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
  }
}
