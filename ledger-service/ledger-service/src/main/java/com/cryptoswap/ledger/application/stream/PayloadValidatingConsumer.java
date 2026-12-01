package com.cryptoswap.ledger.application.stream;

import com.cryptoswap.ledger.domain.exceptions.RetryableException;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

// Base of every Kafka listener. An invalid payload is not retried. A fault that can succeed when tried again is
// rethrown for the binder to retry: a RetryableException, an optimistic-lock conflict, or a transient database fault
// (a connection lost or not obtained, a deadlock, a lock timeout, a failed commit). Every other failure is wrapped as not retryable.
public abstract class PayloadValidatingConsumer<T> implements Consumer<T> {

  private final Validator validator;

  protected PayloadValidatingConsumer(Validator validator) {
    this.validator = validator;
  }

  @Override
  public void accept(@Nullable T payload) {
    if (payload == null) {
      throw new NonRetryableMessageException("The message has no payload", null);
    }
    var violations = validator.validate(payload);
    if (!violations.isEmpty()) {
      throw new NonRetryableMessageException("Invalid payload: " + describe(violations), null);
    }
    try {
      processValid(payload);
    } catch (RuntimeException e) {
      if (isRetryable(e)) {
        throw e;
      }
      throw new NonRetryableMessageException("Cannot process the payload: " + e.getMessage(), e);
    }
  }

  protected abstract void processValid(T payload);

  private static boolean isRetryable(RuntimeException e) {
    return e instanceof RetryableException
      || e instanceof OptimisticLockingFailureException
      || e instanceof TransientDataAccessException
      || e instanceof RecoverableDataAccessException
      || e instanceof DataAccessResourceFailureException
      || e instanceof CannotCreateTransactionException
      || e instanceof TransactionSystemException;
  }

  private static <T> String describe(java.util.Set<ConstraintViolation<T>> violations) {
    return violations.stream()
      .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
      .sorted()
      .collect(Collectors.joining(", "));
  }
}
