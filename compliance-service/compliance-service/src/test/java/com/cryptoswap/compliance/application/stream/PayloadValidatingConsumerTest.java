package com.cryptoswap.compliance.application.stream;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_DEPOSIT_SCREENING_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.compliance.domain.exceptions.RetryableException;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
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

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  private static final class RetryableFailure extends RuntimeException implements RetryableException {

    private static final long serialVersionUID = 1L;
  }

  private static final class Recording extends PayloadValidatingConsumer<DepositScreeningRequest> {

    private final List<DepositScreeningRequest> processed = new ArrayList<>();
    private final Consumer<DepositScreeningRequest> behaviour;

    Recording(Consumer<DepositScreeningRequest> behaviour) {
      super(FACTORY.getValidator());
      this.behaviour = behaviour;
    }

    @Override
    protected void processValid(DepositScreeningRequest payload) {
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
    consumer.accept(SOME_DEPOSIT_SCREENING_REQUEST);

    // then
    assertThat(consumer.processed).containsExactly(SOME_DEPOSIT_SCREENING_REQUEST);
  }

  @Test
  void shouldRefuseAnInvalidPayloadWithoutProcessingIt() {
    // given
    var consumer = new Recording(payload -> {
    });
    var invalid = SOME_DEPOSIT_SCREENING_REQUEST.toBuilder().reference(null).amount(BigDecimal.ZERO).build();

    // when
    var thrown = catchThrowable(() -> consumer.accept(invalid));

    // then
    assertThat(thrown).isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("Invalid DepositScreeningRequest: amount must be greater than 0, reference must not be blank");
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
    var thrown = catchThrowable(() -> consumer.accept(SOME_DEPOSIT_SCREENING_REQUEST));

    // then
    assertThat(thrown).isSameAs(failure);
  }

  static Stream<RuntimeException> finalFailures() {
    return Stream.of(new IllegalArgumentException("USDT has 6 decimals"),
      new org.springframework.dao.DataIntegrityViolationException("out of range"),
      ScreeningProviderClientException.refused(401, new IllegalStateException("401")));
  }

  @ParameterizedTest
  @MethodSource("finalFailures")
  void shouldWrapEveryOtherFailureAsNotRetryable(RuntimeException failure) {
    // given
    var consumer = new Recording(payload -> {
      throw failure;
    });

    // when
    var thrown = catchThrowable(() -> consumer.accept(SOME_DEPOSIT_SCREENING_REQUEST));

    // then
    assertThat(thrown).isInstanceOf(NonRetryableMessageException.class)
      .hasMessage("Processing DepositScreeningRequest failed")
      .hasCause(failure);
  }
}
