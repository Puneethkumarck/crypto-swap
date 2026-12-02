package com.cryptoswap.exchange.application.security;

import com.cryptoswap.exchange.application.config.OpsProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

// The configured operators' key hashes (ADR-0025). A key is the text after "Bearer "; its SHA-256 over
// the UTF-8 bytes is compared with every operator's hash in constant time, and the comparison never
// stops at the first match, so the time taken says nothing about which entry, if any, matched.
@Component
public class OperatorKeys {

  // An operator and the 32 bytes of their key's hash.
  private static final class Entry {

    private final Operator operator;
    private final byte[] keyHash;

    private Entry(Operator operator, byte[] keyHash) {
      this.operator = operator;
      this.keyHash = keyHash.clone();
    }

    private boolean matches(byte[] presented) {
      return MessageDigest.isEqual(presented, keyHash);
    }
  }

  private final List<Entry> entries;

  public OperatorKeys(OpsProperties properties) {
    this.entries = properties.entries().stream()
      .map(entry -> new Entry(new Operator(entry.name()), HexFormat.of().parseHex(entry.keyHash())))
      .toList();
  }

  public Optional<Operator> operatorOf(String key) {
    var presented = sha256(key);
    @Nullable
    Operator matched = null;
    for (var entry : entries) {
      if (entry.matches(presented)) {
        matched = entry.operator;
      }
    }
    return Optional.ofNullable(matched);
  }

  private static byte[] sha256(String key) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      // Every Java platform must provide SHA-256 (MessageDigest's documentation).
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
