package com.cryptoswap.exchange.domain.common.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

// SHA-256 of a text in UTF-8, as 64 lower-case hexadecimal characters.
@NoArgsConstructor(access = PRIVATE)
public final class Sha256 {

  public static String hex(String text) {
    try {
      var digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      // Every Java platform must provide SHA-256 (MessageDigest's documentation).
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
