package com.cryptoswap.exchange.domain.exchange.model;

import java.util.List;
import java.util.Objects;

public record ExchangeSummaryPage(List<ExchangeSummary> items, int page, int size, long total) {

  public ExchangeSummaryPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
