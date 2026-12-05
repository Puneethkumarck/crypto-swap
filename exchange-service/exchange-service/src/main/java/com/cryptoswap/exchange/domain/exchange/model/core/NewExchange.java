package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import java.util.Objects;
import java.util.UUID;

// What creation gathered before the Exchange is recorded: the Exchange ID bound to the key, the
// request, the Estimate it was checked against, the Deposit Address custody-service assigned and the IP key of the
// address the creation came from (ADR-0027).
public record NewExchange(UUID exchangeId, CreateExchange request, Estimate estimate, String depositAddress,
  IpKey creationIpKey) {

  public NewExchange {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(estimate, "estimate");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(creationIpKey, "creationIpKey");
  }
}
