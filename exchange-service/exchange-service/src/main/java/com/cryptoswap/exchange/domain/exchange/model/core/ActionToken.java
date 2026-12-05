package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import java.util.regex.Pattern;

// An action token (ADR-0009, #41): 32 random bytes as unpadded base64url, the shape of the action secret the website
// makes, which a Guest presents in its place. Only its hash is stored (ActionSecretHash); the token itself lives only
// in the email that carries it.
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

  // Never the token itself, so a log line or an exception message cannot carry it.
  @Override
  public String toString() {
    return "ActionToken[hidden]";
  }
}
