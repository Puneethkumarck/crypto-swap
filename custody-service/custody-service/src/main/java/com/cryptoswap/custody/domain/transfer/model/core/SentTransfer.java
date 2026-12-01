package com.cryptoswap.custody.domain.transfer.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// A send the custody vendor accepted: its own transfer ID, the transaction hash, the address the
// coins were sent to, and the network fee in the Asset it is paid in, when the vendor reported it.
// A fee the vendor has not reported yet is null; following the send to its confirmation (#85)
// fills it.
public record SentTransfer(String vendorTransferId, String transactionHash, String destinationAddress,
  @Nullable CryptoAmount networkFee) {

  public SentTransfer {
    Objects.requireNonNull(vendorTransferId, "vendorTransferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
  }
}
