package com.cryptoswap.ledger.domain.posting.model.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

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

  public String key() {
    return exchangeId != null ? exchangeId.toString() : Objects.requireNonNull(depositAddress, "depositAddress");
  }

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

  private static void field(StringBuilder canonical, String value) {
    canonical.append(value.length()).append(':').append(value);
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
