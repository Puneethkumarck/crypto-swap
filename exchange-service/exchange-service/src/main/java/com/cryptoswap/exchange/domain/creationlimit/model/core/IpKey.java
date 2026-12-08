package com.cryptoswap.exchange.domain.creationlimit.model.core;

import java.util.Objects;
import java.util.regex.Pattern;

public record IpKey(String value) {

  private static final Pattern HEX_SHA_256 = Pattern.compile("[0-9a-f]{64}");

  public IpKey {
    Objects.requireNonNull(value, "value");
    if (!HEX_SHA_256.matcher(value).matches()) {
      throw new IllegalArgumentException("An IP key is 64 lower-case hexadecimal characters");
    }
  }

  @Override
  public String toString() {
    return "IpKey[hidden]";
  }
}
