package com.cryptoswap.exchange.api.model;

// The deposit an Exchange recorded, as an operator sees it: the custody vendor's transfer, its transaction hash, the
// amount received, and the confirmations it reached and needs.
public record OpsDepositResponse(
  String transferId,
  String transactionHash,
  CryptoAmountResponse amount,
  int confirmations,
  int requiredConfirmations) {
}
