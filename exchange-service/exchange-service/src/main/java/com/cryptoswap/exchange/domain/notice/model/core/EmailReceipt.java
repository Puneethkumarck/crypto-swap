package com.cryptoswap.exchange.domain.notice.model.core;

import java.util.Objects;

public sealed interface EmailReceipt {

  record Sent(String messageId) implements EmailReceipt {

    public Sent {
      Objects.requireNonNull(messageId, "messageId");
    }
  }

  record Undeliverable() implements EmailReceipt {
  }
}
