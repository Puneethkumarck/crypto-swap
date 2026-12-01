package com.cryptoswap.exchange.api.model;

// The smallest and largest amount a Guest may send for the pair, both in the send Asset.
public record LimitsResponse(Asset send, Asset receive, CryptoAmountResponse minimum,
  CryptoAmountResponse maximum) {
}
