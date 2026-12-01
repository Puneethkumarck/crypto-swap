package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.jspecify.annotations.Nullable;

// The fields of BitGo's wallet webhooks (GET /api/v2/{coin}/wallet/{walletId}/webhooks) that say
// whether a webhook is one of ours. numConfirmations missing means 0; state is active or
// suspended; allToken makes an Ethereum wallet's webhook fire for its token transfers too.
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
