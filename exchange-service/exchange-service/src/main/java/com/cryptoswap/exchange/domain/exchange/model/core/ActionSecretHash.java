package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import java.util.Objects;
import java.util.regex.Pattern;

// The SHA-256 of the action secret the Guest's browser made (ADR-0009, ADR-0012). The secret carries
// at least 256 random bits, so a plain hash cannot be reversed by guessing; only the hash is kept.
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

  // Never the hash itself, so a log line or an exception message cannot carry it.
  @Override
  public String toString() {
    return "ActionSecretHash[hidden]";
  }
}
