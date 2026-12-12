package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public class ConcurrentChangeException extends RuntimeException implements RetryableException {

  private ConcurrentChangeException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static ConcurrentChangeException ofUnassignedDeposit(String key, Throwable cause) {
    return new ConcurrentChangeException(
      "The unassigned deposit %s was changed at the same moment; send the change again".formatted(key), cause);
  }

  public static ConcurrentChangeException ofWriteOff(String subject, Throwable cause) {
    return new ConcurrentChangeException(
      "The write-off %s was changed or recorded at the same moment; send the change again".formatted(subject), cause);
  }

  public static ConcurrentChangeException ofExchange(UUID exchangeId, Throwable cause) {
    return new ConcurrentChangeException(
      "The Exchange %s was changed at the same moment; send the change again".formatted(exchangeId), cause);
  }

  public static ConcurrentChangeException ofRefundAddressArrived(UUID exchangeId) {
    return new ConcurrentChangeException(
      "The Exchange %s got a Refund Address at the same moment; send the change again".formatted(exchangeId), null);
  }

  public static ConcurrentChangeException ofCoinsLeavingTheDepositAddress(UUID exchangeId) {
    return new ConcurrentChangeException(
      "The Exchange %s has a sweep or a move under way from its Deposit Address; wait for its result".formatted(
        exchangeId),
      null);
  }

  public static ConcurrentChangeException ofActionLinkReissue(String idempotencyKey, Throwable cause) {
    return new ConcurrentChangeException(
      "A link was reissued with the Idempotency-Key %s at the same moment; send the change again".formatted(
        idempotencyKey),
      cause);
  }

  public static ConcurrentChangeException ofCreationPause(String scopeReference, Throwable cause) {
    return new ConcurrentChangeException(
      "The creation pause of %s was changed at the same moment; send the change again".formatted(scopeReference),
      cause);
  }

  public static ConcurrentChangeException ofCooldownDepositReview(UUID depositId) {
    return new ConcurrentChangeException(
      "The cooldown deposit %s changed while the review decision was recorded; read it and decide again"
        .formatted(depositId),
      null);
  }

  public static ConcurrentChangeException ofCooldownDepositScreening(UUID depositId) {
    return new ConcurrentChangeException(
      "The cooldown deposit %s was screened again at the same moment; send the change again".formatted(depositId),
      null);
  }
}
