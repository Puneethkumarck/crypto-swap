package com.cryptoswap.exchange.domain.exchange.model.core;

// How custody-service reported a transfer ended: confirmed on chain, or failed.
public enum TransferOutcome {
  COMPLETED, FAILED
}
