package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record OperatorRecovery(
  String idempotencyKey,
  RecoveryAction action,
  String reason,
  Exchange.Stage stage,
  Instant orderedAt,
  @Nullable Instant carriedOutAt) {

  public OperatorRecovery {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(stage, "stage");
    Objects.requireNonNull(orderedAt, "orderedAt");
  }

  public static OperatorRecovery ordered(RecoveryOrder order, Exchange.Stage stage, Instant at) {
    return new OperatorRecovery(order.idempotencyKey(), order.action(), order.reason(), stage,
      at.truncatedTo(ChronoUnit.MICROS), null);
  }

  public boolean isCarriedOut() {
    return carriedOutAt != null;
  }

  public boolean isOrderOf(RecoveryOrder order) {
    return action == order.action() && reason.equals(order.reason());
  }

  public OperatorRecovery carriedOut(Instant at) {
    return new OperatorRecovery(idempotencyKey, action, reason, stage, orderedAt, at.truncatedTo(ChronoUnit.MICROS));
  }
}
