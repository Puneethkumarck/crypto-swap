package com.cryptoswap.ledger.domain.posting.model.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

// A request to record one movement of funds. The reference is the requester's idempotent reference.
public record PostingRequest(UUID exchangeId, String reference, String description, List<RequestedEntry> entries) {

  public PostingRequest {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(description, "description");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
  }

  // A digest of everything the request asks for, so that a redelivery can be told from a different request that
  // reuses the reference. Amounts count by value: 1.50 and 1.5 are the same amount.
  public String fingerprint() {
    var canonical = new StringBuilder()
      .append(exchangeId).append('\n')
      .append(description).append('\n');
    entries.forEach(entry -> canonical
      .append(entry.account()).append(' ')
      .append(entry.side()).append(' ')
      .append(entry.asset()).append(' ')
      .append(entry.amount().stripTrailingZeros().toPlainString()).append('\n'));
    return HexFormat.of().formatHex(sha256().digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      // Every Java platform is required to provide SHA-256.
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
