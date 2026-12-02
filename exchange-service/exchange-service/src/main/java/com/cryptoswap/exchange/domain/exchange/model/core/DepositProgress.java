package com.cryptoswap.exchange.domain.exchange.model.core;

// How far an Exchange's deposit has come, as the Exchange Workflow needs to know it: none recorded yet, gaining
// confirmations, or confirmed.
public enum DepositProgress {
  WAITING, CONFIRMING, CONFIRMED
}
