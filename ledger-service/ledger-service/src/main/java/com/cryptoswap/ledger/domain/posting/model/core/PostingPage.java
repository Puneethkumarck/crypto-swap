package com.cryptoswap.ledger.domain.posting.model.core;

import java.util.List;
import java.util.Objects;

// One page of Postings, oldest first.
public record PostingPage(List<Posting> items, int page, int size, long totalItems) {

  public PostingPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
