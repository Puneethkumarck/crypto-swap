package com.cryptoswap.exchange.api.model;

public record OpsDepositResponse(
  String transferId,
  String transactionHash,
  CryptoAmountResponse amount,
  int confirmations,
  int requiredConfirmations) {
}
