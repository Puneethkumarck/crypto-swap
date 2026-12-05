package com.cryptoswap.exchange.domain.notice.model.core;

import java.util.Objects;

// What the email vendor said of a message (ADR-0028): it took it, under its message ID, or it will not deliver to the
// recipient. A vendor that cannot be reached, or that refuses our own configuration, is an exception instead.
public sealed interface EmailReceipt {

  record Sent(String messageId) implements EmailReceipt {

    public Sent {
      Objects.requireNonNull(messageId, "messageId");
    }
  }

  record Undeliverable() implements EmailReceipt {
  }
}
