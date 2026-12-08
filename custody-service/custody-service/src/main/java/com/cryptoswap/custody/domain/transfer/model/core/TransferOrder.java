package com.cryptoswap.custody.domain.transfer.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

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
