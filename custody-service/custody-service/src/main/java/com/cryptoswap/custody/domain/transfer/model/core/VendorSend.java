package com.cryptoswap.custody.domain.transfer.model.core;

import java.util.Objects;

// What the custody vendor answered about a send: it was sent, or it was refused for good and
// nothing left custody. Any other answer (unavailable, unconfirmed) is an exception, since the
// send may still happen.
public sealed interface VendorSend {

  record Sent(SentTransfer transfer) implements VendorSend {

    public Sent {
      Objects.requireNonNull(transfer, "transfer");
    }
  }

  record Refused(String reason) implements VendorSend {

    public Refused {
      Objects.requireNonNull(reason, "reason");
    }
  }
}
