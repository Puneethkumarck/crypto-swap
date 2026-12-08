package com.cryptoswap.exchange.api.model;

public record DepositResponse(
  String transactionHash,
  CryptoAmountResponse amount,
  int confirmations,
  int requiredConfirmations) {
}
