package com.cryptoswap.custody.domain.transfer.model.core;

import java.util.Objects;

// What the custody vendor answered about a send. Any other answer (unavailable, not taken,
// unconfirmed) is an exception, since the send may still happen.
public sealed interface VendorSend {

  // Sent: the vendor accepted it with its transfer ID and hash, and may report it confirmed. A
  // replaced send is reported as the transfer that replaced it.
  record Sent(SentTransfer transfer) implements VendorSend {

    public Sent {
      Objects.requireNonNull(transfer, "transfer");
    }
  }

  // The vendor refused the request itself and named an error that is not about the dedupe key
  // (insufficient funds): it holds no send for it.
  record Refused(String reason) implements VendorSend {

    public Refused {
      Objects.requireNonNull(reason, "reason");
    }
  }

  // The vendor refused the request naming the dedupe key, or naming no error: it may be refusing
  // a second send under a key it holds an earlier send for.
  record RefusedUnderItsKey(String reason) implements VendorSend {

    public RefusedUnderItsKey {
      Objects.requireNonNull(reason, "reason");
    }
  }

  // The vendor reports the send as one that moved no coins (rejected, failed, removed).
  record MovedNoCoins(String reason) implements VendorSend {

    public MovedNoCoins {
      Objects.requireNonNull(reason, "reason");
    }
  }

  // The vendor reports the send replaced, and the transfer that replaced it cannot be read: the
  // coins may have moved under a hash only an operator can find, so it stays in flight.
  record ReplacedUnresolved(String reason) implements VendorSend {

    public ReplacedUnresolved {
      Objects.requireNonNull(reason, "reason");
    }
  }

  // The vendor took the send and holds it for an approval; it is not a transfer yet. The vendor
  // must not be asked to send it again.
  record AwaitingApproval(String approvalId) implements VendorSend {

    public AwaitingApproval {
      Objects.requireNonNull(approvalId, "approvalId");
    }
  }
}
