package com.cryptoswap.exchange.domain.operatoraction.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.github.f4b6a3.uuid.UuidCreator;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

// One action an operator took in the Ops Console, kept against its subject (#3, story 74): who, what,
// on what, why and when. It is recorded once and never changed, so it has no lifecycle. Time comes from
// the injected Clock (ADR-0011), to the microsecond a TIMESTAMP(6) column keeps. The Ops Console API names it by
// its publicId; the id is the storage key and never leaves the service (Architecture standard).
public record OperatorAction(
  UUID id,
  UUID publicId,
  UserDetails operator,
  OperatorActionType action,
  OperatorActionSubject subject,
  String reason,
  Instant actedAt) {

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
    return new OperatorAction(UuidCreator.getTimeOrderedEpoch(), UuidCreator.getTimeOrderedEpoch(), operator, action,
      subject, reason,
      clock.instant().truncatedTo(ChronoUnit.MICROS));
  }
}
