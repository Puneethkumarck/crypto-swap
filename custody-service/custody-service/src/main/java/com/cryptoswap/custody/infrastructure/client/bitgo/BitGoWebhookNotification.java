package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

// The fields of a BitGo webhook notification that say which transfer to fetch. The others
// (hash, state, value) are never read: the transfer is taken from BitGo's API (ADR-0012).
@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoWebhookNotification(
  @Nullable String type,
  @Nullable String wallet,
  @Nullable String coin,
  @Nullable String transfer) {
}
