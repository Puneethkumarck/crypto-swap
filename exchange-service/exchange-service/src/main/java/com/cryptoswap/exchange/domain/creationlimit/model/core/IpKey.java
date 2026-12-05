package com.cryptoswap.exchange.domain.creationlimit.model.core;

import java.util.Objects;
import java.util.regex.Pattern;

// What creation limits count by: the HMAC-SHA256 of a Guest's address under a secret from configuration, as
// lower-case hex (ADR-0027). An Exchange carries it until it is funded or expired. It is never logged, sent in an
// event or answered.
public record IpKey(String value) {

  private static final Pattern HEX_SHA_256 = Pattern.compile("[0-9a-f]{64}");

  public IpKey {
    Objects.requireNonNull(value, "value");
    if (!HEX_SHA_256.matcher(value).matches()) {
      throw new IllegalArgumentException("An IP key is 64 lower-case hexadecimal characters");
    }
  }

  // Never the key itself, so a log line or an exception message cannot carry it.
  @Override
  public String toString() {
    return "IpKey[hidden]";
  }
}
