package com.cryptoswap.exchange.api.model;

public record OpsPostingEntryResponse(
  LedgerAccount account,
  EntrySide side,
  CryptoAmountResponse amount) {
}
