package com.cryptoswap.custody.domain.transfer.model.core;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// A send the custody vendor accepted: its own transfer ID, the transaction hash, the address the
// coins were sent to, the network fee in the Asset it is paid in when the vendor reported it, and
// whether the vendor reports it confirmed on chain. For a replaced send, these are the
// replacement's. destinationAddress is null when the vendor's report of a send does not say where
// it went (a webhook); the transfer then keeps its own.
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
