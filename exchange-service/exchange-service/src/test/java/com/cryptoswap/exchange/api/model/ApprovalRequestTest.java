package com.cryptoswap.exchange.api.model;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.APPROVAL_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.test.fixtures.InvalidApprovalRequestProvider;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;

class ApprovalRequestTest {

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void shouldAcceptAWholeRequest() {
    // when
    var actual = validator.validate(APPROVAL_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidApprovalRequestProvider.class)
  void shouldRefuseTheFieldAtFault(ApprovalRequest request, Map<String, List<String>> errors) {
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
    var actual = APPROVAL_REQUEST.toString();

    // then
    assertThat(actual).isEqualTo("ApprovalRequest[answer=APPROVE, actionSecret=hidden]");
  }
}
