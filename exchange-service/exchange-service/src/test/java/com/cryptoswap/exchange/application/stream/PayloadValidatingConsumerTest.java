package com.cryptoswap.exchange.application.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.exchange.domain.exceptions.RetryableException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

class PayloadValidatingConsumerTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Payload VALID = new Payload("deposit");

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  private record Payload(@NotBlank String name) {
  }

  private static final class RetryableFailure extends RuntimeException implements RetryableException {

    private static final long serialVersionUID = 1L;
  }

  private static final class Recording extends PayloadValidatingConsumer<Payload> {

    private final List<Payload> processed = new ArrayList<>();
    private final Consumer<Payload> behaviour;

    Recording(Consumer<Payload> behaviour) {
      super(FACTORY.getValidator());
      this.behaviour = behaviour;
    }

    @Override
    protected void processValid(Payload payload) {
      processed.add(payload);
      behaviour.accept(payload);
    }
  }

  @Test
  void shouldProcessAValidPayload() {
    // given
    var consumer = new Recording(payload -> {
    });

    // when
    consumer.accept(VALID);

    // then
    assertThat(consumer.processed).containsExactly(VALID);
  }

  @Test
  void shouldRefuseAnInvalidPayloadWithoutProcessingIt() {
    // given
    var consumer = new Recording(payload -> {
    });

    // when
    var thrown = catchThrowable(() -> consumer.accept(new Payload(" ")));

    // then
    assertThat(thrown).isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("Invalid Payload: name must not be blank");
    assertThat(consumer.processed).isEmpty();
  }

  static Stream<RuntimeException> retryableFailures() {
    return Stream.of(new RetryableFailure(), new OptimisticLockingFailureException("lost"),
      new QueryTimeoutException("slow"), new RecoverableDataAccessException("reconnect"),
      new DataAccessResourceFailureException("connection lost"),
      new CannotCreateTransactionException("no connection"),
      new TransactionSystemException("commit failed", new java.sql.SQLRecoverableException("connection lost")),
      new org.springframework.orm.jpa.JpaSystemException(
        new RuntimeException("flush", new java.sql.SQLTransientConnectionException("pool exhausted"))));
  }

  @ParameterizedTest
  @MethodSource("retryableFailures")
  void shouldRethrowAFailureThatAnotherDeliveryMayFix(RuntimeException failure) {
    // given
    var consumer = new Recording(payload -> {
      throw failure;
    });

    // when
    var thrown = catchThrowable(() -> consumer.accept(VALID));

    // then
    assertThat(thrown).isSameAs(failure);
  }

  static Stream<RuntimeException> finalFailures() {
    return Stream.of(new IllegalArgumentException("BTC has 8 decimals"),
      new NullPointerException("A deposit notification has no transactionHash"),
      new org.springframework.dao.DataIntegrityViolationException("out of range"));
  }

  @ParameterizedTest
  @MethodSource("finalFailures")
  void shouldWrapEveryOtherFailureAsNotRetryable(RuntimeException failure) {
    // given
    var consumer = new Recording(payload -> {
      throw failure;
    });

    // when
    var thrown = catchThrowable(() -> consumer.accept(VALID));

    // then
    assertThat(thrown).isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("Processing Payload failed")
      .hasCause(failure);
  }
}
