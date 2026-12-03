package com.cryptoswap.exchange.domain.unassigneddeposit.model;

import java.util.List;
import java.util.Objects;

// One page of the unassigned deposits, oldest first seen first, with the total kept.
public record UnassignedDepositPage(List<UnassignedDepositSummary> items, int page, int size, long total) {

  public UnassignedDepositPage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
