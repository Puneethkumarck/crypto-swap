package com.cryptoswap.custody.domain.deposit.model.core;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record IncomingTransfer(
  String transferId,
  String transactionHash,
  int confirmations,
  boolean incoming,
  ReceiveState state,
  @Nullable String vendorState,
  List<Credit> credits) {

  public enum ReceiveState {
    LIVE, DROPPED, OTHER
  }

  public IncomingTransfer {
    Objects.requireNonNull(state, "state");
    if (confirmations < 0) {
      throw new IllegalArgumentException("A transfer has no negative confirmations: " + confirmations);
    }
    credits = List.copyOf(credits);
  }

  public boolean isDeposit() {
    return incoming && state == ReceiveState.LIVE && !credits.isEmpty();
  }

  public boolean isDropped() {
    return incoming && state == ReceiveState.DROPPED;
  }

  public String dropReason() {
    return "The custody vendor reports the transfer " + Objects.requireNonNullElse(vendorState, "dropped");
  }
}
