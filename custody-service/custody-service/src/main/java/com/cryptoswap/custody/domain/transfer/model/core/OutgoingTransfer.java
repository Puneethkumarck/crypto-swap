package com.cryptoswap.custody.domain.transfer.model.core;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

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
