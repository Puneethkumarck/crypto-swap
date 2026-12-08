package com.cryptoswap.venue.domain.withdrawal.model.core;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.util.Objects;

public record WithdrawalOrder(String withdrawOrderId, CryptoAmount amount, String address) {

  public WithdrawalOrder {
    Objects.requireNonNull(withdrawOrderId, "withdrawOrderId");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(address, "address");
  }
}
