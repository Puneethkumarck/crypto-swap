package com.cryptoswap.custody.domain.wallet.model.core;

import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.OutgoingTransfer;
import java.util.Objects;

// A transfer of one of our wallets as the custody vendor's API reports it: coins received, which
// may be a deposit, or coins sent, which may settle one of our transfers.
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
