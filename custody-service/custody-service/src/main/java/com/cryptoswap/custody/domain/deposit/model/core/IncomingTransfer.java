package com.cryptoswap.custody.domain.deposit.model.core;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// A transfer as the custody vendor's API reports it, never as its webhook does (ADR-0012).
// incoming: it moves coins into our wallet. state: on its way or confirmed (LIVE), removed, failed
// or replaced (DROPPED), or anything else. vendorState: the state as the vendor names it, null when
// it names none, kept as the reason a deposit is dropped. credits: what it adds to each address of
// our wallet, listed only for a live transfer.
public record IncomingTransfer(
  String transferId,
  String transactionHash,
  int confirmations,
  boolean incoming,
  ReceiveState state,
  @Nullable String vendorState,
  List<Credit> credits) {

  // How far the vendor says the transfer got. A missing or unknown state is OTHER, never a drop.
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

  // Only a live transfer into our wallet is a deposit.
  public boolean isDeposit() {
    return incoming && state == ReceiveState.LIVE && !credits.isEmpty();
  }

  // A transfer into our wallet the vendor reports removed, failed or replaced: any deposit of it is
  // dropped.
  public boolean isDropped() {
    return incoming && state == ReceiveState.DROPPED;
  }

  // Why a deposit of this transfer is dropped, as its status history records it.
  public String dropReason() {
    return "The custody vendor reports the transfer " + Objects.requireNonNullElse(vendorState, "dropped");
  }
}
