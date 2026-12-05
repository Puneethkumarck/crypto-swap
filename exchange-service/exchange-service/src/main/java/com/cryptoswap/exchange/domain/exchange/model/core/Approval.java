package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// What an Exchange in Awaiting Approval waits on (#32): the fresh Estimate's receive amount for the amount received,
// the deadline for the Guest's answer, and once there is one, the answer, the Idempotency-Key it came with (none for a
// timeout) and when it was given. The original Estimate stays on the Exchange.
public record Approval(
  CryptoAmount freshReceive,
  Instant deadline,
  @Nullable ApprovalAnswer answer,
  @Nullable IdempotencyKey answerKey,
  @Nullable Instant answeredAt) {

  public Approval {
    Objects.requireNonNull(freshReceive, "freshReceive");
    Objects.requireNonNull(deadline, "deadline");
    if ((answer == null) != (answeredAt == null)) {
      throw new IllegalArgumentException("An answer and its time come together");
    }
    if (answer != null && answer.isGuestAnswer() != (answerKey != null)) {
      throw new IllegalArgumentException("A Guest's answer, and only one, carries its Idempotency-Key");
    }
  }

  // Awaiting the Guest's answer until the deadline, kept to the microsecond a database column holds.
  public static Approval awaiting(CryptoAmount freshReceive, Instant deadline) {
    return new Approval(freshReceive, deadline.truncatedTo(ChronoUnit.MICROS), null, null, null);
  }

  // The Guest's answer, given with its key at the time.
  public Approval answered(ApprovalAnswer given, IdempotencyKey key, Instant at) {
    if (!given.isGuestAnswer()) {
      throw new IllegalArgumentException("A Guest answers APPROVED or DECLINED, got " + given);
    }
    return new Approval(freshReceive, deadline, given, Objects.requireNonNull(key, "key"),
      at.truncatedTo(ChronoUnit.MICROS));
  }

  // No answer came by the deadline.
  public Approval timedOut(Instant at) {
    return new Approval(freshReceive, deadline, ApprovalAnswer.TIMED_OUT, null, at.truncatedTo(ChronoUnit.MICROS));
  }
}
