package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.domain.exceptions.RetryableException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientException;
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
import org.springframework.transaction.TransactionSystemException;

// The base of every Kafka consumer binding (Architecture standard). An invalid payload, and any failure that another
// delivery cannot fix, becomes a NonRetryableMessageException, which goes to the dead-letter topic at once. A
// RetryableException, an optimistic lock lost, or a database that cannot be reached for the moment (a transient or
// recoverable failure, a lost connection, no connection to start a transaction with) is rethrown, so the message is
// delivered again a bounded number of times first, whether it is the failure or one of its causes. A commit whose
// outcome is unknown is retried too: a redelivery of a recorded reference changes nothing. The standard lists only
// the first two (docs/agents/harness.md).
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

  // The failure or any of its causes: a commit that loses its connection arrives wrapped, for example.
  private static boolean isRetryable(Throwable e) {
    for (Throwable cause = e; cause != null; cause = cause.getCause()) {
      if (isRetryableItself(cause)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isRetryableItself(Throwable e) {
    return e instanceof RetryableException || e instanceof OptimisticLockingFailureException
      || e instanceof TransientDataAccessException || e instanceof RecoverableDataAccessException
      || e instanceof DataAccessResourceFailureException || e instanceof CannotCreateTransactionException
      || e instanceof TransactionSystemException || e instanceof SQLTransientException
      || e instanceof SQLRecoverableException;
  }

  private static String describe(ConstraintViolation<?> violation) {
    return violation.getPropertyPath() + " " + violation.getMessage();
  }
}
