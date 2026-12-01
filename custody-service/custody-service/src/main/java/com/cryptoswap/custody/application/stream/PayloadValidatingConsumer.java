package com.cryptoswap.custody.application.stream;

import com.cryptoswap.custody.domain.exceptions.RetryableException;
import lombok.extern.slf4j.Slf4j;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import jakarta.validation.Validator;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.TransactionException;

// The base of every Kafka listener. A payload that breaks its contract's constraints, or whose
// processing fails for good, is dead-lettered at once and logged at ERROR; a transient failure
// (RetryableException, a lost lock, an unreachable database) is rethrown, so the binder tries the record again
// within its bounded attempts.
@Slf4j
public abstract class PayloadValidatingConsumer<T> implements Consumer<T> {

  private final Validator validator;

  protected PayloadValidatingConsumer(Validator validator) {
    this.validator = validator;
  }

  @Override
  public final void accept(T payload) {
    var violations = validator.validate(payload);
    if (!violations.isEmpty()) {
      var reason = violations.stream()
        .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
        .sorted()
        .collect(Collectors.joining(", "));
      log.error("Message dead-lettered, invalid payload type={} reason={}", payload.getClass().getSimpleName(),
        reason);
      throw new NonRetryableMessageException("Invalid " + payload.getClass().getSimpleName() + ": " + reason, null);
    }
    try {
      processValid(payload);
    } catch (RuntimeException e) {
      if (isTransient(e)) {
        throw e;
      }
      log.error("Message dead-lettered, it cannot be processed type={}", payload.getClass().getSimpleName(), e);
      throw new NonRetryableMessageException(String.valueOf(e.getMessage()), e);
    }
  }

  protected abstract void processValid(T payload);

  // A failure that may pass when tried again: one the domain marks, a lost optimistic lock or
  // deadlock, a database that cannot be reached or a transaction that cannot be opened.
  private static boolean isTransient(RuntimeException e) {
    return e instanceof RetryableException || e instanceof TransientDataAccessException
      || e instanceof RecoverableDataAccessException || e instanceof DataAccessResourceFailureException
      || e instanceof TransactionException;
  }
}
