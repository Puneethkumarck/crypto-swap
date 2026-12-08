package com.cryptoswap.custody.domain.wallet.model.core;

import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.OutgoingTransfer;
import java.util.Objects;

public sealed interface VendorTransfer {

  record Receive(IncomingTransfer incoming) implements VendorTransfer {

    public Receive {
      Objects.requireNonNull(incoming, "incoming");
    }
  }

  record Send(OutgoingTransfer outgoing) implements VendorTransfer {

    public Send {
      Objects.requireNonNull(outgoing, "outgoing");
    }
  }
}
