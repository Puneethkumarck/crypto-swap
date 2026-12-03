package com.cryptoswap.exchange.domain.unassigneddeposit.model.query;

// One page of the unassigned deposits: page 0 to MAX_PAGE, size 1 to 100 (Architecture standard, commands and
// queries). MAX_PAGE keeps the first entry of any page within an int offset, the most Spring Data can address.
public record ListUnassignedDepositsQuery(int page, int size) {

  public static final int DEFAULT_SIZE = 20;
  public static final int MAX_SIZE = 100;
  public static final int MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE;

  public ListUnassignedDepositsQuery {
    if (page < 0 || page > MAX_PAGE) {
      throw new IllegalArgumentException("A page is 0 to %d, got %d".formatted(MAX_PAGE, page));
    }
    if (size < 1 || size > MAX_SIZE) {
      throw new IllegalArgumentException("A page size is 1 to %d, got %d".formatted(MAX_SIZE, size));
    }
  }
}
