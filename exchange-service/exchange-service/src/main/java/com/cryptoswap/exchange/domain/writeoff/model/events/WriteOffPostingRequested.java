package com.cryptoswap.exchange.domain.writeoff.model.events;

import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record WriteOffPostingRequested(
  UUID publicId,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  String description,
  List<PostingEntry> entries) implements StateChangedEvent {

  public WriteOffPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(description, "description");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    if (exchangeId == null && depositAddress == null) {
      throw new IllegalArgumentException("A write-off's Posting names an Exchange or a Deposit Address");
    }
  }

  public String key() {
    return exchangeId != null ? exchangeId.toString() : Objects.requireNonNull(depositAddress, "depositAddress");
  }
}
