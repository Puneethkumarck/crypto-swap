package com.cryptoswap.exchange.domain.notice.model.core;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ActionLinkReissue(UUID exchangeId, String idempotencyKey, String email, String reason,
  Instant requestedAt, @Nullable NoticeOutcome outcome, @Nullable String messageId, @Nullable Instant settledAt) {

  public ActionLinkReissue {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(reason, "reason");
    requestedAt = Objects.requireNonNull(requestedAt, "requestedAt").truncatedTo(ChronoUnit.MICROS);
    settledAt = settledAt == null ? null : settledAt.truncatedTo(ChronoUnit.MICROS);
    if ((outcome == null) != (settledAt == null)) {
      throw new IllegalArgumentException("A settled reissue, and only one, has an outcome and its time");
    }
    if ((outcome == NoticeOutcome.SENT) != (messageId != null)) {
      throw new IllegalArgumentException("A sent reissue, and only one, has the vendor's message ID");
    }
  }

  public static ActionLinkReissue order(UUID exchangeId, ActionLinkOrder order, Clock clock) {
    return new ActionLinkReissue(exchangeId, order.idempotencyKey(), order.email(), order.reason(), clock.instant(),
      null, null, null);
  }

  public boolean isFor(ActionLinkOrder order) {
    return idempotencyKey.equals(order.idempotencyKey()) && email.equals(order.email())
      && reason.equals(order.reason());
  }

  public boolean settled() {
    return outcome != null;
  }

  public ActionLinkReissue settle(EmailReceipt receipt, Clock clock) {
    if (settled()) {
      throw new IllegalStateException("The reissue %s is already settled".formatted(idempotencyKey));
    }
    return switch (receipt) {
      case EmailReceipt.Sent sent -> new ActionLinkReissue(exchangeId, idempotencyKey, email, reason, requestedAt,
        NoticeOutcome.SENT, sent.messageId(), clock.instant());
      case EmailReceipt.Undeliverable undeliverable -> new ActionLinkReissue(exchangeId, idempotencyKey, email,
        reason, requestedAt, NoticeOutcome.UNDELIVERABLE, null, clock.instant());
    };
  }

  @Override
  public String toString() {
    return "ActionLinkReissue[exchangeId=%s, idempotencyKey=%s, outcome=%s]".formatted(exchangeId, idempotencyKey,
      outcome);
  }
}
