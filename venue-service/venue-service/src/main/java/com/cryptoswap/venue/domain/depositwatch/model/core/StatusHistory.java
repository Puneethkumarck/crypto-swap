package com.cryptoswap.venue.domain.depositwatch.model.core;

import com.cryptoswap.venue.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// One entry of a deposit watch's status history: the status it moved to, when, by whom and why.
// Time comes from the injected Clock (ADR-0011), in UTC.
public record StatusHistory(
  DepositWatch.Status status,
  ZonedDateTime changedAt,
  UserDetails changedBy,
  @Nullable String reason) {

  public StatusHistory {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(changedBy, "changedBy");
  }

  public static StatusHistory newStatus(DepositWatch.Status status, Clock clock) {
    return newStatus(status, clock, null);
  }

  public static StatusHistory newStatus(DepositWatch.Status status, Clock clock, @Nullable String reason) {
    return new StatusHistory(status, clock.instant().atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, reason);
  }
}
