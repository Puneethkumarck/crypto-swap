package com.cryptoswap.exchange.api.model;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.test.fixtures.InvalidCreateExchangeRequestProvider;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class CreateExchangeRequestTest {

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void shouldAcceptAWholeRequest() {
    // when
    var actual = validator.validate(CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptARequestWithoutTheOptionalFields() {
    // when
    var actual = validator.validate(createExchangeRequestBuilder().refundAddress(null).email(null).build());

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidCreateExchangeRequestProvider.class)
  void shouldRefuseTheFieldAtFault(String field, CreateExchangeRequest request) {
    // when
    var actual = validator.validate(request).stream().map(ConstraintViolation::getPropertyPath)
      .map(Object::toString).toList();

    // then
    assertThat(actual).containsOnly(field);
  }

  @Test
  void shouldNeverPrintTheActionSecret() {
    // when
    var actual = CREATE_EXCHANGE_REQUEST.toString();

    // then
    assertThat(actual).doesNotContain(SOME_ACTION_SECRET);
  }
}
