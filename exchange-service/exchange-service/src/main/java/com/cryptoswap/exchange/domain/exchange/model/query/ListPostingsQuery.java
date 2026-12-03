package com.cryptoswap.exchange.domain.exchange.model.query;

import java.util.Objects;
import java.util.UUID;

// One page of an Exchange's Postings, oldest first (#36): page 0 to MAX_PAGE, size 1 to 100, ledger-service's own
// largest page. MAX_PAGE keeps the first entry of any page within an int offset.
public record ListPostingsQuery(UUID exchangeId, int page, int size) {

  public static final int DEFAULT_SIZE = 20;
  public static final int MAX_SIZE = 100;
  public static final int MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE;

  public ListPostingsQuery {
    Objects.requireNonNull(exchangeId, "exchangeId");
    if (page < 0 || page > MAX_PAGE) {
      throw new IllegalArgumentException("A page is 0 to %d, got %d".formatted(MAX_PAGE, page));
    }
    if (size < 1 || size > MAX_SIZE) {
      throw new IllegalArgumentException("A page size is 1 to %d, got %d".formatted(MAX_SIZE, size));
    }
  }
}
