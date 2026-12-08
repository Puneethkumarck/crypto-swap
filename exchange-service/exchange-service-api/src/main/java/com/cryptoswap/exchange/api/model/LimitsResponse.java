package com.cryptoswap.exchange.api.model;

public record LimitsResponse(Asset send, Asset receive, CryptoAmountResponse minimum,
  CryptoAmountResponse maximum) {
}
