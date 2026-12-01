package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.domain.exceptions.RetryableException;
import java.util.Comparator;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;

// The base of every Kafka listener (Architecture standard). An invalid payload, and any failure that another
// delivery cannot fix, becomes a NonRetryableMessageException, which goes to the dead-letter topic at once. A
// RetryableException, an optimistic lock lost, or a database that cannot be reached for the moment (a transient or
// recoverable failure, a lost connection, no connection to start a transaction with) is rethrown, so the message is
// delivered again a bounded number of times first. The standard lists only the first two (docs/agents/harness.md).
public abstract class PayloadValidatingConsumer<T> implements Consumer<T> {

  private final Validator validator;

  protected PayloadValidatingConsumer(Validator validator) {
    this.validator = validator;
  }

  @Override
  public void accept(T payload) {
    var violations = validator.validate(payload);
    if (!violations.isEmpty()) {
      throw new NonRetryableMessageException("Invalid %s: %s".formatted(payload.getClass().getSimpleName(),
        violations.stream()
          .map(PayloadValidatingConsumer::describe)
          .sorted(Comparator.naturalOrder())
          .collect(Collectors.joining(", "))),
        null);
    }
    try {
      processValid(payload);
    } catch (RuntimeException e) {
      if (isRetryable(e)) {
        throw e;
      }
      throw new NonRetryableMessageException("Processing %s failed".formatted(payload.getClass().getSimpleName()),
        e);
    }
  }

  protected abstract void processValid(T payload);

  private static boolean isRetryable(RuntimeException e) {
    return e instanceof RetryableException || e instanceof OptimisticLockingFailureException
      || e instanceof TransientDataAccessException || e instanceof RecoverableDataAccessException
      || e instanceof DataAccessResourceFailureException || e instanceof CannotCreateTransactionException;
  }

  private static String describe(ConstraintViolation<?> violation) {
    return violation.getPropertyPath() + " " + violation.getMessage();
  }
}
