package com.cryptoswap.custody.domain.transfer.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// A send the custody vendor accepted: its own transfer ID, the transaction hash, and the network
// fee in the Asset it is paid in, when the vendor reported it.
public record SentTransfer(String vendorTransferId, String transactionHash, @Nullable CryptoAmount networkFee) {

  public SentTransfer {
    Objects.requireNonNull(vendorTransferId, "vendorTransferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
  }
}
