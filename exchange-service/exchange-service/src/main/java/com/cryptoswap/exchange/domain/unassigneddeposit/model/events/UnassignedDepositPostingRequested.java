package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

// An unassigned deposit asks ledger-service to record a movement: the confirmed deposit, or its completed return.
// It names no Exchange but the Deposit Address, by which it is keyed (ADR-0014). Published as a Posting request.
public record UnassignedDepositPostingRequested(
  UUID publicId,
  String depositAddress,
  String reference,
  String description,
  List<PostingEntry> entries) implements StateChangedEvent {

  public UnassignedDepositPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(description, "description");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
  }
}
