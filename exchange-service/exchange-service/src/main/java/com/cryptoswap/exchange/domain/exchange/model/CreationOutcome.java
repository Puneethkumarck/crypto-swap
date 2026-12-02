package com.cryptoswap.exchange.domain.exchange.model;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.Objects;

// The Exchange a creation answers with, and whether this creation recorded it or found it recorded
// by an earlier one with the same key.
public record CreationOutcome(Exchange exchange, boolean created) {

  public CreationOutcome {
    Objects.requireNonNull(exchange, "exchange");
  }

  public static CreationOutcome created(Exchange exchange) {
    return new CreationOutcome(exchange, true);
  }

  public static CreationOutcome replayed(Exchange exchange) {
    return new CreationOutcome(exchange, false);
  }
}
