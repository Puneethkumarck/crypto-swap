package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.AddressScreeningFixtures.SOME_ADDRESS_SCREENING_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class AddressScreeningRequestTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @Test
  void shouldAcceptACompleteRequest() {
    // when
    var actual = violationsOf(SOME_ADDRESS_SCREENING_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAReferenceAndAddressOfOneHundredAndTwentyEightCharacters() {
    // given
    var request = request().reference("r".repeat(128)).address("a".repeat(128)).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  static Stream<Arguments> invalidRequests() {
    return Stream.of(
      Arguments.of(request().exchangeId(null).build(), "exchangeId", "must not be null"),
      Arguments.of(request().reference(null).build(), "reference", "must not be blank"),
      Arguments.of(request().reference("r".repeat(129)).build(), "reference", "size must be between 0 and 128"),
      Arguments.of(request().reference(" ref").build(), "reference", "must not start or end with a space"),
      Arguments.of(request().asset(null).build(), "asset", "must not be null"),
      Arguments.of(request().address(null).build(), "address", "must not be blank"),
      Arguments.of(request().address("a".repeat(129)).build(), "address", "size must be between 0 and 128"),
      Arguments.of(request().address("0xabc ").build(), "address", "must not start or end with a space"));
  }

  @ParameterizedTest
  @MethodSource("invalidRequests")
  void shouldRefuseAnInvalidRequest(AddressScreeningRequest request, String field, String message) {
    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of(field, message));
  }

  @Test
  void shouldRefuseABlankAddress() {
    // given
    var request = request().address("").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).containsOnlyKeys("address");
    assertThat(actual.get("address")).contains("must not be blank");
  }

  private static AddressScreeningRequest.AddressScreeningRequestBuilder request() {
    return SOME_ADDRESS_SCREENING_REQUEST.toBuilder();
  }

  private static Map<String, String> violationsOf(AddressScreeningRequest request) {
    return VALIDATOR.validate(request).stream()
      .collect(Collectors.toMap(violation -> violation.getPropertyPath().toString(),
        ConstraintViolation::getMessage, (first, second) -> first + "; " + second));
  }
}
