package com.cryptoswap.ledger.domain.posting.model.core;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What the Ledger did with one Posting request: posted it, with the Posting's public ID, or refused it, with the
// reason. It is reported to the requester through the outbox.
public record PostingResult(
  UUID exchangeId,
  String reference,
  PostingOutcome outcome,
  @Nullable UUID postingId,
  @Nullable RefusalReason refusalReason) {

  public PostingResult {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }

  public static PostingResult posted(Posting posting) {
    return new PostingResult(posting.exchangeId(), posting.reference(), PostingOutcome.POSTED, posting.publicId(),
      null);
  }

  public static PostingResult refused(PostingRefusal refusal) {
    return new PostingResult(refusal.exchangeId(), refusal.reference(), PostingOutcome.REFUSED, null,
      refusal.reason());
  }
}
