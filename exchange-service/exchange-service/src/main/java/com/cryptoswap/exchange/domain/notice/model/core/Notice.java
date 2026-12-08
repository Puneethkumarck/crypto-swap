package com.cryptoswap.exchange.domain.notice.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record Notice(UUID exchangeId, NoticeKind kind, NoticeOutcome outcome, @Nullable String messageId,
  Instant recordedAt) {

  public Notice {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(outcome, "outcome");
    recordedAt = Objects.requireNonNull(recordedAt, "recordedAt").truncatedTo(ChronoUnit.MICROS);
    if ((outcome == NoticeOutcome.SENT) != (messageId != null)) {
      throw new IllegalArgumentException("A sent notice, and only one, has the vendor's message ID");
    }
  }

  public static Notice of(UUID exchangeId, NoticeKind kind, EmailReceipt receipt, Instant at) {
    return switch (receipt) {
      case EmailReceipt.Sent sent -> new Notice(exchangeId, kind, NoticeOutcome.SENT, sent.messageId(), at);
      case EmailReceipt.Undeliverable undeliverable ->
        new Notice(exchangeId, kind, NoticeOutcome.UNDELIVERABLE, null, at);
    };
  }
}
