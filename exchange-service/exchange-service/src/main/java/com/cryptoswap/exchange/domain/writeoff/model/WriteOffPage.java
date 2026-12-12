package com.cryptoswap.exchange.domain.writeoff.model;

import java.util.List;
import java.util.Objects;

public record WriteOffPage(List<WriteOffSummary> items, int page, int size, long total) {

  public WriteOffPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
