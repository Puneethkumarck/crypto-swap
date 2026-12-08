package com.cryptoswap.exchange.domain.exchange.model;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.Objects;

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
