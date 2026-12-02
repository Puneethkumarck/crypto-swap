package com.cryptoswap.exchange.domain.operatoraction.model.query;

import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import java.util.Objects;

// One page of a subject's operator actions, newest first: page from 0, size 1 to 100 (Architecture
// standard, commands and queries).
public record ListOperatorActionsQuery(OperatorActionSubject subject, int page, int size) {

  public static final int DEFAULT_SIZE = 20;
  public static final int MAX_SIZE = 100;

  public ListOperatorActionsQuery {
    Objects.requireNonNull(subject, "subject");
    if (page < 0) {
      throw new IllegalArgumentException("A page is 0 or more, got %d".formatted(page));
    }
    if (size < 1 || size > MAX_SIZE) {
      throw new IllegalArgumentException("A page size is 1 to %d, got %d".formatted(MAX_SIZE, size));
    }
  }
}
