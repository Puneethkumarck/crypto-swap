package com.cryptoswap.venue.domain.withdrawal.model.events;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.util.Objects;
import java.util.UUID;

// A request to withdraw the amount from the Venue to the address, for an Exchange.
public record RequestWithdrawal(UUID exchangeId, String idempotencyReference, CryptoAmount amount, String address) {

  public RequestWithdrawal {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyReference, "idempotencyReference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(address, "address");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A withdrawal sends a positive amount, got " + amount.value().toPlainString());
    }
  }
}
