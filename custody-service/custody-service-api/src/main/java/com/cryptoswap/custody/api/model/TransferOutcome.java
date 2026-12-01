package com.cryptoswap.custody.api.model;

// How a transfer request ended: COMPLETED once the custody vendor accepted the send, FAILED when
// nothing was sent.
public enum TransferOutcome {
  COMPLETED, FAILED
}
