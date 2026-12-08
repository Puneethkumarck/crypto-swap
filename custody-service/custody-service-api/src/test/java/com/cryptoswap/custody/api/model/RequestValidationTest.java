package com.cryptoswap.custody.api.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class RequestValidationTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();

  private record FieldError(String field, String message) {
  }

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidValidateAddressRequestProvider.class)
  void shouldRefuseAnInvalidValidationRequest(ValidateAddressRequest request, String field, String message) {
    // when
    var errors = errorsOf(VALIDATOR.validate(request));

    // then
    assertThat(errors).containsExactly(new FieldError(field, message));
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidAssignDepositAddressRequestProvider.class)
  void shouldRefuseAnInvalidAssignment(AssignDepositAddressRequest request, String field, String message) {
    // when
    var errors = errorsOf(VALIDATOR.validate(request));

    // then
    assertThat(errors).containsExactly(new FieldError(field, message));
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidRequestTransferCommandProvider.class)
  void shouldRefuseAnInvalidTransferRequest(RequestTransferCommand command, String field, String message) {
    // when
    var errors = errorsOf(VALIDATOR.validate(command));

    // then
    assertThat(errors).containsExactly(new FieldError(field, message));
  }

  @Test
  void shouldAcceptAValidTransferRequest() {
    // when
    var errors = VALIDATOR.validate(CustodyApiFixtures.SWEEP_ETH_COMMAND);

    // then
    assertThat(errors).isEmpty();
  }

  // The null is the point: it is what a publisher may send.
  @SuppressWarnings("NullAway")
  @Test
  void shouldRefuseAReleaseWithoutExchangeId() {
    // when
    var errors = errorsOf(VALIDATOR.validate(new ReleaseDepositAddressCommand(null)));

    // then
    assertThat(errors).containsExactly(new FieldError("exchangeId", "must not be null"));
  }

  @Test
  void shouldAcceptAValidValidationRequest() {
    // when
    var errors = VALIDATOR.validate(CustodyApiFixtures.VALIDATE_ETH_ADDRESS_FOR_BTC);

    // then
    assertThat(errors).isEmpty();
  }

  @Test
  void shouldAcceptAValidAssignment() {
    // when
    var errors = VALIDATOR.validate(CustodyApiFixtures.ASSIGN_ETH_REQUEST);

    // then
    assertThat(errors).isEmpty();
  }

  private static <T> List<FieldError> errorsOf(Set<ConstraintViolation<T>> violations) {
    return violations.stream()
      .map(violation -> new FieldError(violation.getPropertyPath().toString(), violation.getMessage()))
      .toList();
  }
}
