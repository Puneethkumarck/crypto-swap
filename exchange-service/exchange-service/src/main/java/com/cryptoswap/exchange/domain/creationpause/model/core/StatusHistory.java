package com.cryptoswap.exchange.domain.creationpause.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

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
