package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;
import java.util.regex.Pattern;

public record ActionSecretHash(String value) {

  private static final Pattern HEX_SHA_256 = Pattern.compile("[0-9a-f]{64}");

  public ActionSecretHash {
    Objects.requireNonNull(value, "value");
    if (!HEX_SHA_256.matcher(value).matches()) {
      throw new IllegalArgumentException("An action secret hash is 64 lower-case hexadecimal characters");
    }
  }

  public static ActionSecretHash of(String secret) {
    return new ActionSecretHash(Sha256.hex(secret));
  }

  public boolean matches(String secret) {
    return MessageDigest.isEqual(Sha256.hex(secret).getBytes(StandardCharsets.US_ASCII),
      value.getBytes(StandardCharsets.US_ASCII));
  }

  @Override
  public String toString() {
    return "ActionSecretHash[hidden]";
  }
}
