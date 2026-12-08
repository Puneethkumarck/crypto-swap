package com.cryptoswap.venue.domain.withdrawal.model.core;

import com.cryptoswap.venue.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record StatusHistory(
  Withdrawal.Status status,
  ZonedDateTime changedAt,
  UserDetails changedBy,
  @Nullable String reason) {

  public StatusHistory {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(changedBy, "changedBy");
  }

  public static StatusHistory newStatus(Withdrawal.Status status, Clock clock, @Nullable String reason) {
    return new StatusHistory(status, clock.instant().truncatedTo(ChronoUnit.MICROS).atZone(ZoneOffset.UTC),
      UserDetails.SYSTEM_USER, reason);
  }
}
