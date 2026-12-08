package com.cryptoswap.custody.domain.deposit.model.core;

import com.cryptoswap.custody.domain.common.model.StoredTime;
import com.cryptoswap.custody.domain.common.model.UserDetails;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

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
    return new StatusHistory(status, StoredTime.now(clock).atZone(ZoneOffset.UTC),
      UserDetails.SYSTEM_USER, reason);
  }
}
