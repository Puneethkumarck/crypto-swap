package com.cryptoswap.custody.domain.transfer.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// What the custody vendor is asked to send: the amount, from which wallet, to which address (none:
// the holding wallet's own), under a dedupe key that is the same on every attempt, so the vendor
// sends it at most once.
public record TransferOrder(
  String dedupeKey,
  CryptoAmount amount,
  WalletSource source,
  @Nullable String destinationAddress) {

  public TransferOrder {
    Objects.requireNonNull(dedupeKey, "dedupeKey");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(source, "source");
  }
}
