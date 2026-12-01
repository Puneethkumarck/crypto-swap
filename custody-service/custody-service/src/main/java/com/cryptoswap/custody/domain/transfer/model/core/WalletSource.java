package com.cryptoswap.custody.domain.transfer.model.core;

// The wallet coins leave from: DEPOSITS, the Asset's wallet the Deposit Addresses belong to, or
// HOLDING, the wallet for unclaimed funds (ADR-0004).
public enum WalletSource {
  DEPOSITS, HOLDING
}
