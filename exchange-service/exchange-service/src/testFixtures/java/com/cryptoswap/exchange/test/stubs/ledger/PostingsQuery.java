package com.cryptoswap.exchange.test.stubs.ledger;

import java.util.UUID;

// The page of an Exchange's Postings ledger-service is asked for.
public record PostingsQuery(UUID exchangeId, int page, int size) {

  public String path() {
    return "/internal/v1/exchanges/%s/postings".formatted(exchangeId);
  }
}
