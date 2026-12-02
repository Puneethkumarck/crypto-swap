package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

// One entry of a deposit's status history: the status it moved to, when and by whom. Time comes
// from the injected Clock (ADR-0011), in UTC, to the microsecond the database keeps.
public record StatusHistory(
  Deposit.Status status,
  ZonedDateTime changedAt,
  UserDetails changedBy) {

  public StatusHistory {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(changedBy, "changedBy");
  }

  public static StatusHistory newStatus(Deposit.Status status, Clock clock) {
    return new StatusHistory(status, clock.instant().truncatedTo(ChronoUnit.MICROS).atZone(ZoneOffset.UTC),
      UserDetails.SYSTEM_USER);
  }
}
