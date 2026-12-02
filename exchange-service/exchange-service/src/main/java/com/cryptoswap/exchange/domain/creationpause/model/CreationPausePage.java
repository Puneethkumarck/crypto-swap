package com.cryptoswap.exchange.domain.creationpause.model;

import java.util.List;
import java.util.Objects;

// One page of the scopes paused now, all pairs first and then the pairs by reference, with the total
// paused.
public record CreationPausePage(List<PausedCreation> items, int page, int size, long total) {

  public CreationPausePage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
