package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ExtraDepositPostingRequested(UUID publicId, String reference, String description,
  List<PostingEntry> entries) implements StateChangedEvent {

  public ExtraDepositPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(description, "description");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
  }
}
