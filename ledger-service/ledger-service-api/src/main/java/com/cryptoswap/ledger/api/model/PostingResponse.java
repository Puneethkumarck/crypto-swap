package com.cryptoswap.ledger.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PostingResponse(
  UUID postingId,
  UUID exchangeId,
  String reference,
  String description,
  Instant postedAt,
  List<PostingEntry> entries) {
}
