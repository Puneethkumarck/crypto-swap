package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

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
