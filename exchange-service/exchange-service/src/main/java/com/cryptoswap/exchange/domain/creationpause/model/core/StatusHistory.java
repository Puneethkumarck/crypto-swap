package com.cryptoswap.exchange.domain.creationpause.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

// One entry of a creation pause's status history: the status it moved to, when, by which operator and
// why. Time comes from the injected Clock (ADR-0011), in UTC, to the microsecond a TIMESTAMP(6) column
// keeps. Every change is an operator's, with a reason.
public record StatusHistory(
  CreationPause.Status status,
  ZonedDateTime changedAt,
  UserDetails changedBy,
  String reason) {

  public StatusHistory {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(changedBy, "changedBy");
    Objects.requireNonNull(reason, "reason");
  }

  public static StatusHistory newStatus(CreationPause.Status status, UserDetails changedBy, String reason,
    Clock clock) {
    return new StatusHistory(status, clock.instant().truncatedTo(ChronoUnit.MICROS).atZone(ZoneOffset.UTC),
      changedBy, reason);
  }
}
