package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;

public record DepositJson(
  String transferId,
  String transactionHash,
  String amount,
  Asset asset,
  int confirmations,
  int requiredConfirmations) {
}
