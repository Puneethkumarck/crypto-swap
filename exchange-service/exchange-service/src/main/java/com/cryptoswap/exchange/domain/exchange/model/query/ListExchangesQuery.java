package com.cryptoswap.exchange.domain.exchange.model.query;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange.Status;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ListExchangesQuery(
  @Nullable UUID exchangeId,
  @Nullable Status status,
  @Nullable String address,
  @Nullable String transactionHash,
  int page,
  int size) {

  public static final int DEFAULT_SIZE = 20;
  public static final int MAX_SIZE = 100;
  public static final int MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE;
  public static final int MAX_VALUE_LENGTH = 128;

  public ListExchangesQuery {
    requireValue("address", address);
    requireValue("transactionHash", transactionHash);
    if (page < 0 || page > MAX_PAGE) {
      throw new IllegalArgumentException("A page is 0 to %d, got %d".formatted(MAX_PAGE, page));
    }
    if (size < 1 || size > MAX_SIZE) {
      throw new IllegalArgumentException("A page size is 1 to %d, got %d".formatted(MAX_SIZE, size));
    }
  }

  private static void requireValue(String name, @Nullable String value) {
    if (value != null && (value.isBlank() || value.length() > MAX_VALUE_LENGTH)) {
      throw new IllegalArgumentException(
        "A search %s is 1 to %d characters, not blank".formatted(name, MAX_VALUE_LENGTH));
    }
  }
}
