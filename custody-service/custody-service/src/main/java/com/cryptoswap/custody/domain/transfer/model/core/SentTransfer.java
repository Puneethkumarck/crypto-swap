package com.cryptoswap.custody.domain.transfer.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record SentTransfer(String vendorTransferId, String transactionHash, @Nullable String destinationAddress,
  @Nullable CryptoAmount networkFee, boolean confirmed) {

  public SentTransfer {
    Objects.requireNonNull(vendorTransferId, "vendorTransferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
  }

  public SentTransfer withDestination(String destination) {
    return new SentTransfer(vendorTransferId, transactionHash, destination, networkFee, confirmed);
  }
}
