package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoWebhookNotification(
  @Nullable String type,
  @Nullable String wallet,
  @Nullable String coin,
  @Nullable String transfer) {
}
