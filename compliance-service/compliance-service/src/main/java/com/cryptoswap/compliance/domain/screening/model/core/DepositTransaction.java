package com.cryptoswap.compliance.domain.screening.model.core;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import java.util.Objects;

public record DepositTransaction(String depositAddress, String transactionHash, CryptoAmount amount) {

  public DepositTransaction {
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
  }

  public Asset asset() {
    return amount.asset();
  }
}
