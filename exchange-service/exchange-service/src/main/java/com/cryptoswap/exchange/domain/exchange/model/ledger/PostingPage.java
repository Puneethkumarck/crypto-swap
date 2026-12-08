package com.cryptoswap.exchange.domain.exchange.model.ledger;

import java.util.List;
import java.util.Objects;

public record PostingPage(List<Posting> items, int page, int size, long total) {

  public PostingPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
