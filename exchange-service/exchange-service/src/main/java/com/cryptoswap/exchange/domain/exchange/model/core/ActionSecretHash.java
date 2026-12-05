package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Sha256;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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

  // Whether the secret is the one this hash was made from. The two hashes are compared in constant time, so the time
  // an answer takes says nothing of how close a guess came.
  public boolean matches(String secret) {
    return MessageDigest.isEqual(Sha256.hex(secret).getBytes(StandardCharsets.US_ASCII),
      value.getBytes(StandardCharsets.US_ASCII));
  }

  // Never the hash itself, so a log line or an exception message cannot carry it.
  @Override
  public String toString() {
    return "ActionSecretHash[hidden]";
  }
}
