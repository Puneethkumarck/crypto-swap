package com.cryptoswap.custody.domain.transfer.model.core;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// A send out of one of our wallets as the custody vendor's API reports it, never as its webhook
// does (ADR-0012). transferId and transactionHash are the vendor's for this send; sequenceId is
// the dedupe key it was sent under, when the vendor reports one; replaces names the transfer IDs
// and hashes of the sends it replaced. report is what the vendor reports about the send (Sent,
// confirmed or not, for a replaced send the transfer that replaced it, or MovedNoCoins, or
// ReplacedUnresolved), or null while the send has no hash yet.
public record OutgoingTransfer(
  String transferId,
  @Nullable String transactionHash,
  @Nullable String sequenceId,
  List<String> replaces,
  @Nullable VendorSend report) {

  public OutgoingTransfer {
    Objects.requireNonNull(transferId, "transferId");
    replaces = List.copyOf(replaces);
  }
}
