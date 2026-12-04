package com.cryptoswap.ledger.domain.posting.model.core;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What the Ledger did with one Posting request: posted it, with the Posting's public ID, or refused it, with the
// reason. It is reported to the requester through the outbox.
public record PostingResult(
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  PostingOutcome outcome,
  @Nullable UUID postingId,
  @Nullable RefusalReason refusalReason) {

  public PostingResult {
    if (exchangeId == null && depositAddress == null) {
      throw new IllegalArgumentException("A Posting result names an Exchange or a Deposit Address");
    }
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }

  // The key the result is published under: the Exchange ID, else the Deposit Address (ADR-0014).
  public String key() {
    return exchangeId != null ? exchangeId.toString() : Objects.requireNonNull(depositAddress, "depositAddress");
  }

  public static PostingResult posted(Posting posting) {
    return new PostingResult(posting.exchangeId(), posting.depositAddress(), posting.reference(), PostingOutcome.POSTED,
      posting.publicId(),
      null);
  }

  public static PostingResult refused(PostingRefusal refusal) {
    return new PostingResult(refusal.exchangeId(), refusal.depositAddress(), refusal.reference(),
      PostingOutcome.REFUSED, null,
      refusal.reason());
  }
}
