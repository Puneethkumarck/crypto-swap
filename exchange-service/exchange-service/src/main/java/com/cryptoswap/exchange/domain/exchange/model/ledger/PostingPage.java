package com.cryptoswap.exchange.domain.exchange.model.ledger;

import java.util.List;
import java.util.Objects;

// One page of an Exchange's Postings, oldest first, with the total ledger-service holds for it.
public record PostingPage(List<Posting> items, int page, int size, long total) {

  public PostingPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
