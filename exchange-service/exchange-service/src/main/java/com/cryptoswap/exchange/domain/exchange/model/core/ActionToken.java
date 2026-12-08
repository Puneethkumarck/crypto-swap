package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import java.util.regex.Pattern;

public record ActionToken(String value) {

  private static final Pattern BASE64URL_32_BYTES = Pattern.compile("[A-Za-z0-9_-]{43}");

  public ActionToken {
    Objects.requireNonNull(value, "value");
    if (!BASE64URL_32_BYTES.matcher(value).matches()) {
      throw new IllegalArgumentException("An action token is 43 base64url characters");
    }
  }

  public ActionSecretHash hash() {
    return ActionSecretHash.of(value);
  }

  @Override
  public String toString() {
    return "ActionToken[hidden]";
  }
}
