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

@Component
public class OperatorKeys {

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
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
