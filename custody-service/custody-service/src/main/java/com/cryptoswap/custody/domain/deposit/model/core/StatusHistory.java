package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// One entry of a deposit's status history: the status it moved to, when, by whom and why. Time
// comes from the injected Clock (ADR-0011), in UTC, to the microsecond the database keeps.
public record StatusHistory(
  Deposit.Status status,
  ZonedDateTime changedAt,
  UserDetails changedBy,
  @Nullable String reason) {

  public StatusHistory {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(changedBy, "changedBy");
  }

  public static StatusHistory newStatus(Deposit.Status status, Clock clock, @Nullable String reason) {
    return new StatusHistory(status, clock.instant().truncatedTo(ChronoUnit.MICROS).atZone(ZoneOffset.UTC),
      UserDetails.SYSTEM_USER, reason);
  }
}
