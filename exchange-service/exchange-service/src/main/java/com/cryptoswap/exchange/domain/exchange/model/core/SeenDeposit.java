package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;

public record SeenDeposit(String transferId, String transactionHash, CryptoAmount amount, int confirmations) {

  public SeenDeposit {
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
    if (transferId.isBlank()) {
      throw new IllegalArgumentException("A deposit has a transfer ID");
    }
    if (transactionHash.isBlank()) {
      throw new IllegalArgumentException("A deposit has a transaction hash");
    }
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A deposit has a positive amount, got " + amount);
    }
    if (confirmations < 0) {
      throw new IllegalArgumentException("Confirmations are never negative, got " + confirmations);
    }
  }
}
