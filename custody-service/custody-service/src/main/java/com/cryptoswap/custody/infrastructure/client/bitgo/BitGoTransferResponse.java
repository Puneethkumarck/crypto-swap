package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.jspecify.annotations.Nullable;

// The fields of BitGo's transfer (GET /api/v2/{coin}/wallet/{walletId}/transfer/{transferId})
// that a deposit or a sent transfer is built from. feeString is the network fee in base units of
// the Asset it is paid in (wei for an ERC-20 transfer). Each entry is one address's balance change in base units; its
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
  @Nullable String feeString,
  @Nullable List<Entry> entries) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Entry(@Nullable String address, @Nullable String wallet, @Nullable String valueString) {
  }
}
