package com.cryptoswap.custody.domain.transfer.model.core;

import java.util.Objects;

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

  record RefusedUnderItsKey(String reason) implements VendorSend {

    public RefusedUnderItsKey {
      Objects.requireNonNull(reason, "reason");
    }
  }

  record MovedNoCoins(String reason) implements VendorSend {

    public MovedNoCoins {
      Objects.requireNonNull(reason, "reason");
    }
  }

  record ReplacedUnresolved(String reason) implements VendorSend {

    public ReplacedUnresolved {
      Objects.requireNonNull(reason, "reason");
    }
  }

  record AwaitingApproval(String approvalId) implements VendorSend {

    public AwaitingApproval {
      Objects.requireNonNull(approvalId, "approvalId");
    }
  }
}
