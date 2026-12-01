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
    var canonical = new StringBuilder();
    field(canonical, exchangeId.toString());
    field(canonical, description);
    field(canonical, String.valueOf(entries.size()));
    entries.forEach(entry -> {
      field(canonical, entry.account().name());
      field(canonical, entry.side().name());
      field(canonical, entry.asset().name());
      field(canonical, entry.amount().stripTrailingZeros().toPlainString());
    });
    return HexFormat.of().formatHex(sha256().digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
  }

  // Each field is written with its length first, so no text inside one field can pass for another field.
  private static void field(StringBuilder canonical, String value) {
    canonical.append(value.length()).append(':').append(value);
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
