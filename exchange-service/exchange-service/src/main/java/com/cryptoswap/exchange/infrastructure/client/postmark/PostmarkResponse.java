package com.cryptoswap.exchange.infrastructure.client.postmark;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

// Postmark's answer to a send, and the body of its error answers: ErrorCode 0 and the MessageID of a message taken,
// or the code of a refusal (406: an inactive recipient). Its Message is never logged, since it can name the
// recipient.
@JsonIgnoreProperties(ignoreUnknown = true)
record PostmarkResponse(
  @JsonProperty("ErrorCode") @Nullable Integer errorCode,
  @JsonProperty("MessageID") @Nullable String messageId) {
}
