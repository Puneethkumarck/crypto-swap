package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record ExtraDepositOrder(
  ExtraDepositOrderKind kind,
  String idempotencyKey,
  @Nullable String destinationAddress,
  String reason,
  String operator,
  @Nullable CryptoAmount feeEstimate,
  Instant orderedAt,
  boolean carriedOut) {

  public ExtraDepositOrder {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(orderedAt, "orderedAt");
    if ((kind == ExtraDepositOrderKind.RETURN) != (destinationAddress != null)) {
      throw new IllegalArgumentException("Only a return order names a destination address, got " + kind);
    }
    if (kind != ExtraDepositOrderKind.RETURN && feeEstimate != null) {
      throw new IllegalArgumentException("Only a return order carries a fee estimate, got " + kind);
    }
  }

  ExtraDepositOrder done() {
    return new ExtraDepositOrder(kind, idempotencyKey, destinationAddress, reason, operator, feeEstimate, orderedAt,
      true);
  }

  boolean sameAs(ExtraDepositOrder other) {
    return kind == other.kind && Objects.equals(destinationAddress, other.destinationAddress)
      && reason.equals(other.reason);
  }
}
