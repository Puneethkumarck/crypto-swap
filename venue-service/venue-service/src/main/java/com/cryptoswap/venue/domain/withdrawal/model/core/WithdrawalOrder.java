package com.cryptoswap.venue.domain.withdrawal.model.core;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.util.Objects;

// What the Venue is asked to send, or looked up by: the amount to the address, under the
// withdrawOrderId the Venue keeps for it.
public record WithdrawalOrder(String withdrawOrderId, CryptoAmount amount, String address) {

  public WithdrawalOrder {
    Objects.requireNonNull(withdrawOrderId, "withdrawOrderId");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(address, "address");
  }
}
