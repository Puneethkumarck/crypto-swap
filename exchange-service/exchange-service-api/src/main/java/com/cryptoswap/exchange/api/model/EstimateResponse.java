package com.cryptoswap.exchange.api.model;

public record EstimateResponse(
  Asset send,
  Asset receive,
  Side side,
  CryptoAmountResponse sendAmount,
  CryptoAmountResponse receiveAmount,
  CryptoAmountResponse minimum,
  CryptoAmountResponse maximum) {
}
