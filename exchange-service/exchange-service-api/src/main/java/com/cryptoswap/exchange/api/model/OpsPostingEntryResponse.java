package com.cryptoswap.exchange.api.model;

// One line of a Posting: an amount of one Asset on one side of one account.
public record OpsPostingEntryResponse(
  LedgerAccount account,
  EntrySide side,
  CryptoAmountResponse amount) {
}
