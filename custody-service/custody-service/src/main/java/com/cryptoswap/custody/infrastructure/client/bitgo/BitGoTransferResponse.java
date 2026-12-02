package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// The fields of BitGo's transfer (GET /api/v2/{coin}/wallet/{walletId}/transfer/{transferId})
// that a deposit or a sent transfer is built from. feeString is the network fee in base units of
// the Asset it is paid in (wei for an ERC-20 transfer). Each entry is one address's balance change
// in base units; its wallet is present for an address of a wallet our token can see. sequenceId is
// the dedupe key a send was made under. replacedBy and replaces hold transaction IDs; metadata
// holds the transfer IDs under the same keys.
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

  // One key and value; a key may appear more than once.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Metadata(@Nullable String key, @Nullable String value) {
  }

  // The transfer IDs metadata lists under the key, then the transaction IDs listed at the top,
  // skipping blanks.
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
