package com.cryptoswap.exchange.infrastructure.client.postmark;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
record PostmarkResponse(
  @JsonProperty("ErrorCode") @Nullable Integer errorCode,
  @JsonProperty("MessageID") @Nullable String messageId) {
}
