package com.cryptoswap.exchange.api.model;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.test.fixtures.InvalidCreateExchangeRequestProvider;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
  void shouldRefuseTheFieldAtFault(CreateExchangeRequest request, Map<String, List<String>> errors) {
    // when
    var actual = validator.validate(request).stream().collect(Collectors.groupingBy(
      violation -> violation.getPropertyPath().toString(),
      Collectors.collectingAndThen(Collectors.mapping(ConstraintViolation::getMessage, Collectors.toList()),
        messages -> messages.stream().sorted().toList())));

    // then
    assertThat(actual).isEqualTo(errors);
  }

  @Test
  void shouldNeverPrintTheActionSecret() {
    // when
    var actual = CREATE_EXCHANGE_REQUEST.toString();

    // then
    assertThat(actual).doesNotContain(SOME_ACTION_SECRET);
  }
}
