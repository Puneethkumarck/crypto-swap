package com.cryptoswap.exchange.infrastructure.db.exchange;

import org.jspecify.annotations.Nullable;

public record DepositAddressCooldownJson(
  String endsAt,
  @Nullable String releasedAt,
  @Nullable String heldBy,
  @Nullable String heldAt) {
}
