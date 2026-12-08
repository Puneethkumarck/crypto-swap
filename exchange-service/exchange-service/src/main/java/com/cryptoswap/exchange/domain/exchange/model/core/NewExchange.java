package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.estimate.model.core.Estimate;
import java.util.Objects;
import java.util.UUID;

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
