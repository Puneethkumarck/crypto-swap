package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;

// The deposit an Exchange recorded, stored as one JSON value in its row's deposit column (Coding Standards,
// Persistence: a nested value object with no identity of its own). The amount is a decimal string, since a JSON
// number may be read back as a double and lose digits.
public record DepositJson(
  String transferId,
  String transactionHash,
  String amount,
  Asset asset,
  int confirmations,
  int requiredConfirmations) {
}
