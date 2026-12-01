package com.cryptoswap.ledger.api.model;

import lombok.Builder;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// A request to record one movement of funds, published to ledger-service's Posting requests topic and keyed by
// the Exchange ID (ADR-0014). The reference is the requester's idempotent reference: a request with a reference
// already processed changes nothing.
@Builder(toBuilder = true)
public record PostingRequestedEvent(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 128) String reference,
  @NotBlank @Size(max = 255) String description,
  @NotNull @Size(min = 2, max = 100) List<@NotNull @Valid PostingEntry> entries) {
}
