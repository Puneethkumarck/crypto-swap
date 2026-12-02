package com.cryptoswap.exchange.api.model;

// The deposit an Exchange recorded, as a Guest sees it: its transaction hash, the amount received in its Asset,
// and the confirmations it has reached and needs before the Exchange moves on.
public record DepositResponse(
  String transactionHash,
  CryptoAmountResponse amount,
  int confirmations,
  int requiredConfirmations) {
}
