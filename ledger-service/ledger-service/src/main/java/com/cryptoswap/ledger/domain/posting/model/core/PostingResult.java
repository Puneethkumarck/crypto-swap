package com.cryptoswap.ledger.domain.posting.model.core;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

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
