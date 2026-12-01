package com.cryptoswap.ledger.application.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.ledger.domain.exceptions.DuplicateReferenceException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

class PayloadValidatingConsumerTest {

  private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

  private record Payload(@NotBlank String name) {
  }

  private static final class Recording extends PayloadValidatingConsumer<Payload> {

    private final List<Payload> processed = new ArrayList<>();
    private final RuntimeException failure;

    Recording(RuntimeException failure) {
      super(VALIDATOR);
      this.failure = failure;
    }

    @Override
    protected void processValid(Payload payload) {
      processed.add(payload);
      if (failure != null) {
        throw failure;
      }
    }
  }

  @Test
  void shouldProcessAValidPayload() {
    // given
    var consumer = new Recording(null);

    // when
    consumer.accept(new Payload("valid"));

    // then
    assertThat(consumer.processed).containsExactly(new Payload("valid"));
  }

  @Test
  void shouldRefuseAnInvalidPayloadWithoutProcessingIt() {
    // given
    var consumer = new Recording(null);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload(" ")))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("Invalid payload: name must not be blank");
    assertThat(consumer.processed).isEmpty();
  }

  @Test
  void shouldRefuseAMissingPayload() {
    // given
    var consumer = new Recording(null);

    // when / then
    assertThatThrownBy(() -> consumer.accept(null))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("The message has no payload");
  }

  @Test
  void shouldRethrowARetryableFault() {
    // given
    var fault = DuplicateReferenceException.of("r", new IllegalStateException("duplicate key"));
    var consumer = new Recording(fault);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("valid"))).isSameAs(fault);
  }

  @Test
  void shouldRethrowAnOptimisticLockingFailure() {
    // given
    var fault = new OptimisticLockingFailureException("stale");
    var consumer = new Recording(fault);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("valid"))).isSameAs(fault);
  }

  static Stream<RuntimeException> transientDatabaseFaults() {
    return Stream.of(new CannotAcquireLockException("deadlock"), new QueryTimeoutException("timeout"),
      new RecoverableDataAccessException("connection lost"), new CannotCreateTransactionException("pool empty"),
      new DataAccessResourceFailureException("connection dropped"), new TransactionSystemException("commit failed"));
  }

  @ParameterizedTest
  @MethodSource("transientDatabaseFaults")
  void shouldRethrowATransientDatabaseFault(RuntimeException fault) {
    // given
    var consumer = new Recording(fault);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("valid"))).isSameAs(fault);
  }

  @Test
  void shouldWrapAnyOtherFailureAsNotRetryable() {
    // given
    var fault = new IllegalArgumentException("bad data");
    var consumer = new Recording(fault);

    // when / then
    assertThatThrownBy(() -> consumer.accept(new Payload("valid")))
      .isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("Cannot process the payload: bad data")
      .hasCause(fault);
  }
}
