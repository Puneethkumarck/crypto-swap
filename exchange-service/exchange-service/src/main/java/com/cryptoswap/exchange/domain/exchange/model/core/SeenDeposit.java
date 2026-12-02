package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;

// A deposit as custody-service reports it from the custody vendor's API (ADR-0012): the vendor's transfer ID,
// the transaction hash, the amount in the Asset actually received (always positive: a record of nothing received is
// bad data, dead-lettered at the consumer), and the confirmations it has so far.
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
