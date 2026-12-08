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

  private static boolean isTransient(RuntimeException e) {
    return e instanceof RetryableException || e instanceof TransientDataAccessException
      || e instanceof RecoverableDataAccessException || e instanceof DataAccessResourceFailureException
      || e instanceof TransactionException;
  }
}
