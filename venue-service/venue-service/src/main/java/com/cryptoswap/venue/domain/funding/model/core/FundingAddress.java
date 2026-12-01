package com.cryptoswap.venue.domain.funding.model.core;

import com.cryptoswap.venue.domain.common.model.Asset;
import java.util.Objects;

// The Venue's deposit address for an Asset on the Asset's own network: where a sweep sends it.
public record FundingAddress(Asset asset, String address) {

  public FundingAddress {
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(address, "address");
    if (address.isBlank()) {
      throw new IllegalArgumentException("A funding address of " + asset + " cannot be blank");
    }
  }
}
