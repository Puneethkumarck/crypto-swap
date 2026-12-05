package com.cryptoswap.exchange.domain.exceptions;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

// Another operator changed the same record at the same moment, and that change was kept; this one
// changed nothing and may be sent again. Retryable, so a consumer whose change lost the race, such as two first
// notifications of one unassigned deposit, is delivered again and finds the change that was kept.
public class ConcurrentChangeException extends RuntimeException implements RetryableException {

  private ConcurrentChangeException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static ConcurrentChangeException ofUnassignedDeposit(String key, Throwable cause) {
    return new ConcurrentChangeException(
      "The unassigned deposit %s was changed at the same moment; send the change again".formatted(key), cause);
  }

  public static ConcurrentChangeException ofExchange(UUID exchangeId, Throwable cause) {
    return new ConcurrentChangeException(
      "The Exchange %s was changed at the same moment; send the change again".formatted(exchangeId), cause);
  }

  // An operator put a Refund Address on file after the refund Activity read the Exchange without one (#42): the
  // Activity tries again and now finds it.
  public static ConcurrentChangeException ofRefundAddressArrived(UUID exchangeId) {
    return new ConcurrentChangeException(
      "The Exchange %s got a Refund Address at the same moment; send the change again".formatted(exchangeId), null);
  }

  // Two reissues of an Exchange's action link came with one new Idempotency-Key at once (#43).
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
}
