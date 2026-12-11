package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;

public record SeenDepositJson(String transferId, String transactionHash, String amount, Asset asset,
  int confirmations) {
}
