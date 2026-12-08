package com.cryptoswap.exchange.domain.exchange.model.ledger;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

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
