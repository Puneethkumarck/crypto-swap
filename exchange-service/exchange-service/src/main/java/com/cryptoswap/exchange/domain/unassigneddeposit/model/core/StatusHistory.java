package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// One entry of an unassigned deposit's status history: the status it moved to, when, by whom and why. Time comes
// from the injected Clock (ADR-0011), in UTC, to the microsecond a TIMESTAMP(6) column keeps. The system makes every
// change but a return, which an operator asks for with a reason; a failed return keeps custody-service's reason, cut
// to the MAX_REASON_LENGTH characters its column keeps.
public record StatusHistory(
  UnassignedDeposit.Status status,
  ZonedDateTime changedAt,
  UserDetails changedBy,
  @Nullable String reason) {

  public static final int MAX_REASON_LENGTH = 1024;

  public StatusHistory {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(changedBy, "changedBy");
  }

  public static StatusHistory newStatus(UnassignedDeposit.Status status, UserDetails changedBy,
    @Nullable String reason, Clock clock) {
    var kept = reason == null || reason.length() <= MAX_REASON_LENGTH ? reason : reason.substring(0, MAX_REASON_LENGTH);
    return new StatusHistory(status, clock.instant().truncatedTo(ChronoUnit.MICROS).atZone(ZoneOffset.UTC),
      changedBy, kept);
  }
}
