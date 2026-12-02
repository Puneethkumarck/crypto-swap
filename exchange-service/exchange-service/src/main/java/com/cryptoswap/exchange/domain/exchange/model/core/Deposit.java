package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;

// The deposit an Exchange recorded: the vendor's transfer, its transaction hash, the amount received, the
// confirmations it has reached, and the confirmations its Asset needed when it was first seen, kept so a
// change of configuration never moves a deposit already being counted.
public record Deposit(
  String transferId,
  String transactionHash,
  CryptoAmount amount,
  int confirmations,
  int requiredConfirmations) {

  public Deposit {
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A deposit has a positive amount, got " + amount);
    }
    if (confirmations < 0) {
      throw new IllegalArgumentException("Confirmations are never negative, got " + confirmations);
    }
    if (requiredConfirmations < 1) {
      throw new IllegalArgumentException("A deposit needs at least one confirmation, got " + requiredConfirmations);
    }
  }

  // A deposit seen for the first time, needing the confirmations its Asset needs now.
  public static Deposit firstSeen(SeenDeposit seen, RequiredConfirmations required) {
    return new Deposit(seen.transferId(), seen.transactionHash(), seen.amount(), seen.confirmations(),
      required.of(seen.amount().asset()));
  }

  public Deposit withConfirmations(int reached) {
    return new Deposit(transferId, transactionHash, amount, reached, requiredConfirmations);
  }

  public boolean isConfirmed() {
    return confirmations >= requiredConfirmations;
  }
}
