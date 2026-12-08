package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OpsPostingResponse(
  UUID postingId,
  String reference,
  String description,
  Instant postedAt,
  List<OpsPostingEntryResponse> entries) {
}
