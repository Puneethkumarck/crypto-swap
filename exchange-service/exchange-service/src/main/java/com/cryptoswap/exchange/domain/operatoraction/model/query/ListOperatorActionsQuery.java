package com.cryptoswap.exchange.domain.operatoraction.model.query;

import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import java.util.Objects;

// One page of a subject's operator actions, newest first: page 0 to MAX_PAGE, size 1 to 100 (Architecture
// standard, commands and queries). MAX_PAGE keeps the first entry of any page within an int offset, the
// most Spring Data can address.
public record ListOperatorActionsQuery(OperatorActionSubject subject, int page, int size) {

  public static final int DEFAULT_SIZE = 20;
  public static final int MAX_SIZE = 100;
  public static final int MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE;

  public ListOperatorActionsQuery {
    Objects.requireNonNull(subject, "subject");
    if (page < 0 || page > MAX_PAGE) {
      throw new IllegalArgumentException("A page is 0 to %d, got %d".formatted(MAX_PAGE, page));
    }
    if (size < 1 || size > MAX_SIZE) {
      throw new IllegalArgumentException("A page size is 1 to %d, got %d".formatted(MAX_SIZE, size));
    }
  }
}
