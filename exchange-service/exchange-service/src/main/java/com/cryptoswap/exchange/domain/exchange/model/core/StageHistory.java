package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// One entry of an Exchange's Stage history: the Stage it moved to, when, by whom and why. Time comes
// from the injected Clock (ADR-0011), in UTC, to the microsecond a TIMESTAMP(6) column keeps.
public record StageHistory(
  Exchange.Stage stage,
  ZonedDateTime changedAt,
  UserDetails changedBy,
  @Nullable String reason) {

  public StageHistory {
    Objects.requireNonNull(stage, "stage");
    Objects.requireNonNull(changedAt, "changedAt");
    Objects.requireNonNull(changedBy, "changedBy");
  }

  public static StageHistory newStage(Exchange.Stage stage, Instant at) {
    return new StageHistory(stage, at.truncatedTo(ChronoUnit.MICROS).atZone(ZoneOffset.UTC),
      UserDetails.SYSTEM_USER, null);
  }
}
