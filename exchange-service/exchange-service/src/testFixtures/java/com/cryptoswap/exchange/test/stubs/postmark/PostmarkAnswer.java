package com.cryptoswap.exchange.test.stubs.postmark;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

public record PostmarkAnswer(
  @JsonProperty("ErrorCode") int errorCode,
  @JsonProperty("Message") String message,
  @JsonProperty("MessageID") @Nullable String messageId) {

  public static PostmarkAnswer taken(String messageId) {
    return new PostmarkAnswer(0, "OK", messageId);
  }

  public static PostmarkAnswer refused(int errorCode, String message) {
    return new PostmarkAnswer(errorCode, message, null);
  }
}
