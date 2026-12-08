package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoTransferResponse(
  @Nullable String id,
  @Nullable String coin,
  @Nullable String wallet,
  @Nullable String txid,
  @Nullable Integer confirmations,
  @Nullable String state,
  @Nullable String type,
  @Nullable String feeString,
  @Nullable List<Entry> entries,
  @Nullable String sequenceId,
  @Nullable List<String> replacedBy,
  @Nullable List<String> replaces,
  @Nullable List<Metadata> metadata) {

  static final String REPLACED_BY = "replacedBy";
  static final String REPLACES = "replaces";

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Entry(@Nullable String address, @Nullable String wallet, @Nullable String valueString) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Metadata(@Nullable String key, @Nullable String value) {
  }

  List<String> referencesUnder(String key) {
    var references = new ArrayList<String>();
    for (var entry : Objects.requireNonNullElse(metadata, List.<Metadata>of())) {
      if (entry != null && key.equals(entry.key()) && entry.value() != null && !entry.value().isBlank()) {
        references.add(entry.value());
      }
    }
    var listed = REPLACED_BY.equals(key) ? replacedBy : replaces;
    for (var reference : Objects.requireNonNullElse(listed, List.<String>of())) {
      if (reference != null && !reference.isBlank()) {
        references.add(reference);
      }
    }
    return List.copyOf(references);
  }
}
