package com.cryptoswap.ledger.domain.posting.model.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A request to record one movement of funds. The reference is the requester's idempotent reference. It names the
// Exchange the funds belong to or, for a deposit to an address no Exchange holds, the Deposit Address (ADR-0014).
public record PostingRequest(
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  String description,
  List<RequestedEntry> entries) {

  public PostingRequest {
    if (exchangeId == null && depositAddress == null) {
      throw new IllegalArgumentException("A Posting request names an Exchange or a Deposit Address");
    }
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(description, "description");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
  }

  // The key its result is published under: the Exchange ID, else the Deposit Address (ADR-0014).
  public String key() {
    return exchangeId != null ? exchangeId.toString() : Objects.requireNonNull(depositAddress, "depositAddress");
  }

  // A digest of everything the request asks for, so that a redelivery can be told from a different request that
  // reuses the reference. Amounts count by value: 1.50 and 1.5 are the same amount. A request with an Exchange ID
  // and no Deposit Address digests as it did before Deposit Addresses were added, so recorded fingerprints still
  // match their redeliveries; a missing Exchange ID is an empty field, and a Deposit Address is a last field after
  // the entries, whose count comes first.
  public String fingerprint() {
    var canonical = new StringBuilder();
    field(canonical, exchangeId == null ? "" : exchangeId.toString());
    field(canonical, description);
    field(canonical, String.valueOf(entries.size()));
    entries.forEach(entry -> {
      field(canonical, entry.account().name());
      field(canonical, entry.side().name());
      field(canonical, entry.asset().name());
      field(canonical, entry.amount().stripTrailingZeros().toPlainString());
    });
    if (depositAddress != null) {
      field(canonical, depositAddress);
    }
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
