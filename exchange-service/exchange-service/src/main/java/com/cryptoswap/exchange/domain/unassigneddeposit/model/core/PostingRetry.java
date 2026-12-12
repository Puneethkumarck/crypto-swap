package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record PostingRetry(
  String idempotencyKey,
  RetriedPosting posting,
  @Nullable Integer returnAttempt,
  String reason,
  UserDetails operator) {

  public PostingRetry {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(posting, "posting");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(operator, "operator");
    var namesAnAttempt = posting == RetriedPosting.RETURN || posting == RetriedPosting.FEE;
    if (!namesAnAttempt && returnAttempt != null) {
      throw new IllegalArgumentException("Only a retry of a return or fee Posting names a return attempt");
    }
    if (namesAnAttempt && (returnAttempt == null || returnAttempt < 1)) {
      throw new IllegalArgumentException("A retry of a return or fee Posting names its return attempt, from 1");
    }
  }

  public static PostingRetry of(PostingRetryOrder order, RetriedPosting posting, @Nullable Integer returnAttempt) {
    return new PostingRetry(order.idempotencyKey(), posting, returnAttempt, order.reason(), order.operator());
  }

  public boolean retries(RetriedPosting retried, @Nullable Integer attempt) {
    return posting == retried && Objects.equals(returnAttempt, attempt);
  }
}
