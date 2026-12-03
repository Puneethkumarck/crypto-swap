package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// The latest return of an unassigned deposit: its attempt (1 for the first, one more after each failure), the
// operator's order, the amount sent and the amount withheld toward the network fee (zero for a token, whose ETH fee
// we pay), then custody-service's result: the hash and fee of a completed send, or why it failed.
public record DepositReturn(
  int attempt,
  String idempotencyKey,
  String destinationAddress,
  String reason,
  String requestedBy,
  CryptoAmount amount,
  CryptoAmount withheld,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable String failureReason) {

  public DepositReturn {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(requestedBy, "requestedBy");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(withheld, "withheld");
    if (attempt < 1) {
      throw new IllegalArgumentException("A return's attempt starts at 1, got " + attempt);
    }
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A return sends a positive amount, got " + amount);
    }
    if (withheld.value().signum() < 0 || withheld.asset() != amount.asset()) {
      throw new IllegalArgumentException("A return withholds nothing negative, in its own Asset, got " + withheld);
    }
  }

  // Whether order is the one this return was made from: the same key, address and reason.
  public boolean isMadeFrom(ReturnOrder order) {
    return idempotencyKey.equals(order.idempotencyKey()) && destinationAddress.equals(order.destinationAddress())
      && reason.equals(order.reason());
  }

  DepositReturn completed(String hash, @Nullable CryptoAmount fee) {
    return new DepositReturn(attempt, idempotencyKey, destinationAddress, reason, requestedBy, amount, withheld,
      hash, fee, null);
  }

  DepositReturn failed(@Nullable String hash, String why, @Nullable CryptoAmount fee) {
    return new DepositReturn(attempt, idempotencyKey, destinationAddress, reason, requestedBy, amount, withheld,
      hash, fee, why);
  }
}
