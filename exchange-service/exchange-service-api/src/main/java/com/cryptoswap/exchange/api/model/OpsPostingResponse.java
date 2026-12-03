package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

// One Posting of an Exchange, as ledger-service recorded it: its ID, reference, description, time and entries.
public record OpsPostingResponse(
  UUID postingId,
  String reference,
  String description,
  Instant postedAt,
  List<OpsPostingEntryResponse> entries) {
}
