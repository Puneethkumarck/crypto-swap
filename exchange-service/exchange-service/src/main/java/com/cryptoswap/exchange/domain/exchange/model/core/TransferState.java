package com.cryptoswap.exchange.domain.exchange.model.core;

// Where a transfer exchange-service asked custody-service for stands: requested and not yet reported, reported
// confirmed on chain, or reported failed.
public enum TransferState {
  REQUESTED, COMPLETED, FAILED
}
