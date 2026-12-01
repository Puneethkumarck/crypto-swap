package com.cryptoswap.venue.api.model;

import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.SELL_ETH_FOR_USDT_COMMAND;
import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class PlaceVenueOrderCommandTest {

  private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

  record Violation(String field, String message) {
  }

  @Test
  void shouldAcceptACompleteCommand() {
    // when
    var violations = VALIDATOR.validate(SELL_ETH_FOR_USDT_COMMAND);

    // then
    assertThat(violations).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidPlaceVenueOrderCommandProvider.class)
  void shouldRefuseACommandThatBreaksAConstraint(PlaceVenueOrderCommand command, String field, String message) {
    // when
    var violations = VALIDATOR.validate(command);

    // then
    assertThat(violations)
      .extracting(violation -> new Violation(violation.getPropertyPath().toString(), violation.getMessage()))
      .containsExactly(new Violation(field, message));
  }
}
