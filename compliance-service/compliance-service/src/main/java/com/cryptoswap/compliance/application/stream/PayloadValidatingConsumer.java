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
