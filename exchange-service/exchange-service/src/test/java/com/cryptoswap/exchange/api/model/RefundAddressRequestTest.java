package com.cryptoswap.exchange.api.model;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundAddressRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class RefundAddressRequestTest {

  private static final String NOT_AN_ACTION_SECRET = "must match \"[A-Za-z0-9_-]{43,128}\"";

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void shouldAcceptAWholeRequest() {
    // when
    var actual = validator.validate(REFUND_ADDRESS_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("invalidRequests")
  void shouldRefuseTheFieldAtFault(RefundAddressRequest request, Map<String, List<String>> errors) {
    // when
    var actual = validator.validate(request).stream().collect(Collectors.groupingBy(
      violation -> violation.getPropertyPath().toString(),
      Collectors.collectingAndThen(Collectors.mapping(ConstraintViolation::getMessage, Collectors.toList()),
        messages -> messages.stream().sorted().toList())));

    // then
    assertThat(actual).isEqualTo(errors);
  }

  static Stream<Arguments> invalidRequests() {
    return Stream.of(
      Arguments.of(refundAddressRequestBuilder().refundAddress(null).build(),
        Map.of("refundAddress", List.of("must not be blank"))),
      Arguments.of(refundAddressRequestBuilder().refundAddress(" ").build(),
        Map.of("refundAddress", List.of("must not be blank"))),
      Arguments.of(refundAddressRequestBuilder().refundAddress("a".repeat(129)).build(),
        Map.of("refundAddress", List.of("size must be between 0 and 128"))),
      Arguments.of(refundAddressRequestBuilder().actionSecret(null).build(),
        Map.of("actionSecret", List.of("must not be null"))),
      Arguments.of(refundAddressRequestBuilder().actionSecret("too-short").build(),
        Map.of("actionSecret", List.of(NOT_AN_ACTION_SECRET))),
      Arguments.of(refundAddressRequestBuilder().actionSecret("a".repeat(129)).build(),
        Map.of("actionSecret", List.of(NOT_AN_ACTION_SECRET))));
  }

  @Test
  void shouldNeverPrintTheActionSecretOrTheAddress() {
    // when
    var actual = REFUND_ADDRESS_REQUEST.toString();

    // then
    assertThat(actual).doesNotContain(SOME_ACTION_SECRET).doesNotContain(SOME_REFUND_ADDRESS);
  }
}
