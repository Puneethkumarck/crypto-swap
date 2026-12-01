package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.jspecify.annotations.Nullable;

// The fields of BitGo's transfer (GET /api/v2/{coin}/wallet/{walletId}/transfer/{transferId})
// that a deposit is built from. Each entry is one address's balance change in base units; its
// wallet is present for an address of a wallet our token can see.
@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoTransferResponse(
  @Nullable String id,
  @Nullable String coin,
  @Nullable String wallet,
  @Nullable String txid,
  @Nullable Integer confirmations,
  @Nullable String state,
  @Nullable String type,
  @Nullable List<Entry> entries) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Entry(@Nullable String address, @Nullable String wallet, @Nullable String valueString) {
  }
}
