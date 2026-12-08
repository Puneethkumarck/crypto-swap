package com.cryptoswap.exchange.domain.operatoraction.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.github.f4b6a3.uuid.UuidCreator;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record OperatorAction(
  UUID id,
  UUID publicId,
  UserDetails operator,
  OperatorActionType action,
  OperatorActionSubject subject,
  String reason,
  Instant actedAt,
  @Nullable String idempotencyKey) {

  public OperatorAction {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(actedAt, "actedAt");
  }

  public static OperatorAction record(UserDetails operator, OperatorActionType action,
    OperatorActionSubject subject, String reason, Clock clock) {
    return keyed(operator, action, subject, reason, null, clock);
  }

  public static OperatorAction keyed(UserDetails operator, OperatorActionType action, OperatorActionSubject subject,
    String reason, @Nullable String idempotencyKey, Clock clock) {
    return new OperatorAction(UuidCreator.getTimeOrderedEpoch(), UuidCreator.getTimeOrderedEpoch(), operator, action,
      subject, reason, clock.instant().truncatedTo(ChronoUnit.MICROS), idempotencyKey);
  }
}
