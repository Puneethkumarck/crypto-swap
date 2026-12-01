package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_DEPOSIT_SCREENING_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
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

class DepositScreeningRequestTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @Test
  void shouldAcceptACompleteRequest() {
    // when
    var actual = violationsOf(SOME_DEPOSIT_SCREENING_REQUEST);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAReferenceOfOneHundredAndTwentyEightCharacters() {
    // given
    var request = SOME_DEPOSIT_SCREENING_REQUEST.toBuilder().reference("r".repeat(128)).build();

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
      Arguments.of(request().depositAddress("0xabc ").build(), "depositAddress",
        "must not start or end with a space"),
      Arguments.of(request().transactionHash("0x" + "a".repeat(127)).build(), "transactionHash",
        "size must be between 0 and 128"),
      Arguments.of(request().amount(null).build(), "amount", "must not be null"),
      Arguments.of(request().amount(BigDecimal.ZERO).build(), "amount", "must be greater than 0"),
      Arguments.of(request().amount(new BigDecimal("-1")).build(), "amount", "must be greater than 0"),
      Arguments.of(request().amount(new BigDecimal("1E+2147483647")).build(), "amount",
        "must be less than or equal to 99999999999999999999.999999999999999999"),
      Arguments.of(request().amount(new BigDecimal("0.0000000000000000001")).build(), "amount",
        "numeric value out of bounds (<20 digits>.<18 digits> expected)"));
  }

  @ParameterizedTest
  @MethodSource("invalidRequests")
  void shouldRefuseAnInvalidRequest(DepositScreeningRequest request, String field, String message) {
    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of(field, message));
  }

  @Test
  void shouldAcceptTheLargestAmountTheRecordKeeps() {
    // given
    var request = request().amount(new BigDecimal("99999999999999999999.999999999999999999")).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldRefuseAnAmountOfMoreThanTwentyWholeDigits() {
    // given
    var request = request().amount(new BigDecimal("1e20")).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).containsOnlyKeys("amount");
    assertThat(actual.get("amount")).contains("numeric value out of bounds (<20 digits>.<18 digits> expected)");
  }

  @Test
  void shouldRefuseABlankTransactionHash() {
    // given
    var request = request().transactionHash("").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).containsOnlyKeys("transactionHash");
    assertThat(actual.get("transactionHash")).contains("must not be blank");
  }

  private static DepositScreeningRequest.DepositScreeningRequestBuilder request() {
    return SOME_DEPOSIT_SCREENING_REQUEST.toBuilder();
  }

  private static Map<String, String> violationsOf(DepositScreeningRequest request) {
    return VALIDATOR.validate(request).stream()
      .collect(Collectors.toMap(violation -> violation.getPropertyPath().toString(),
        ConstraintViolation::getMessage, (first, second) -> first + "; " + second));
  }
}
