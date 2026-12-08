package com.cryptoswap.exchange.infrastructure.db.exchange;

import org.jspecify.annotations.Nullable;

// The cooldown an Exchange keeps its Deposit Address through (#33), stored as one JSON value in its row's
// deposit_address_cooldown column, as the approval is. Times are ISO-8601 strings: Jackson writes an Instant as a JSON
// number of seconds, which is read back as a double and loses the microseconds.
public record DepositAddressCooldownJson(
  String endsAt,
  @Nullable String releasedAt,
  @Nullable String heldBy,
  @Nullable String heldAt) {
}
