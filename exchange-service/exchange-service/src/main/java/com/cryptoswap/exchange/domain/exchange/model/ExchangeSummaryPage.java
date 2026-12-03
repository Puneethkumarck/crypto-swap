package com.cryptoswap.exchange.domain.exchange.model;

import java.util.List;
import java.util.Objects;

// One page of the Exchanges a search matched, newest first, with the total it matched.
public record ExchangeSummaryPage(List<ExchangeSummary> items, int page, int size, long total) {

  public ExchangeSummaryPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
