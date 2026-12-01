package com.cryptoswap.compliance.api.model;

// What a compliance operator decided for an Exchange held in Verifying: let it continue, or send it to refund.
public enum ReviewOutcome {
  RELEASE, REFUND
}
