package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import java.util.Objects;
import java.util.UUID;

// What creation gathered before the Exchange is recorded: the Exchange ID bound to the key, the
// request, the Estimate it was checked against and the Deposit Address custody-service assigned.
public record NewExchange(UUID exchangeId, CreateExchange request, Estimate estimate, String depositAddress) {

  public NewExchange {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(estimate, "estimate");
    Objects.requireNonNull(depositAddress, "depositAddress");
  }
}
