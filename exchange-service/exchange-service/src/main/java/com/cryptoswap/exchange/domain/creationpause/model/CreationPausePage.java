package com.cryptoswap.exchange.domain.creationpause.model;

import java.util.List;
import java.util.Objects;

public record CreationPausePage(List<PausedCreation> items, int page, int size, long total) {

  public CreationPausePage {
    items = List.copyOf(Objects.requireNonNull(items, "items"));
  }
}
