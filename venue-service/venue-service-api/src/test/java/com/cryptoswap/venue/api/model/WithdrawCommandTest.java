package com.cryptoswap.venue.api.model;

import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.WITHDRAW_ETH_COMMAND;
import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.withdrawCommandBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.ValueSource;

class WithdrawCommandTest {

  private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

  record Violation(String field, String message) {
  }

  @Test
  void shouldAcceptACompleteCommand() {
    // when
    var violations = VALIDATOR.validate(WITHDRAW_ETH_COMMAND);

    // then
    assertThat(violations).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"1HPn8Rx2y6nNSfagQBKy27GB99Vbzg89wv", "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq", "x"})
  void shouldAcceptTheAddressesOfOurAssets(String address) {
    // given
    var command = withdrawCommandBuilder().address(address).build();

    // when
    var violations = VALIDATOR.validate(command);

    // then
    assertThat(violations).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidWithdrawCommandProvider.class)
  void shouldRefuseACommandThatBreaksAConstraint(WithdrawCommand command, String field, String message) {
    // when
    var violations = VALIDATOR.validate(command);

    // then
    assertThat(violations)
      .extracting(violation -> new Violation(violation.getPropertyPath().toString(), violation.getMessage()))
      .containsExactly(new Violation(field, message));
  }
}
