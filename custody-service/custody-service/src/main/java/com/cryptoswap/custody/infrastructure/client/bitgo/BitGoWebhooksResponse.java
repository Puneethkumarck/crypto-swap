package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoWebhooksResponse(@Nullable List<@Nullable Webhook> webhooks) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Webhook(
    @Nullable String id,
    @Nullable String type,
    @Nullable String url,
    @Nullable Integer numConfirmations,
    @Nullable Boolean allToken,
    @Nullable String state) {
  }
}
