package com.cryptoswap.exchange.test.stubs.ledger;

import java.util.UUID;

public record PostingsQuery(UUID exchangeId, int page, int size) {

  public String path() {
    return "/internal/v1/exchanges/%s/postings".formatted(exchangeId);
  }
}
