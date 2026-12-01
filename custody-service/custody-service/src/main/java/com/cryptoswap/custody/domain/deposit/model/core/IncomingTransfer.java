package com.cryptoswap.custody.domain.deposit.model.core;

import java.util.List;

// A transfer as the custody vendor's API reports it, never as its webhook does (ADR-0012).
// incoming: it moves coins into our wallet. live: it is on its way or confirmed, not failed,
// replaced or removed. credits: what it adds to each address of our wallet.
public record IncomingTransfer(
  String transferId,
  String transactionHash,
  int confirmations,
  boolean incoming,
  boolean live,
  List<Credit> credits) {

  public IncomingTransfer {
    if (confirmations < 0) {
      throw new IllegalArgumentException("A transfer has no negative confirmations: " + confirmations);
    }
    credits = List.copyOf(credits);
  }

  // Only a live transfer into our wallet is a deposit.
  public boolean isDeposit() {
    return incoming && live && !credits.isEmpty();
  }
}
