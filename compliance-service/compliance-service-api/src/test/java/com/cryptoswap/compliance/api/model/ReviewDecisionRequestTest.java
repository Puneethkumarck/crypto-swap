package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DEPOSIT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_REVIEW_DECISION_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Collectors;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.EnumSource;

class ReviewDecisionRequestTest {

  private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = FACTORY.getValidator();

  @AfterAll
  static void closeFactory() {
    FACTORY.close();
  }

  @ParameterizedTest
  @EnumSource(value = ReviewOutcome.class, names = {"RELEASE", "REFUND"})
  void shouldAcceptEachOutcomeWithoutADepositReference(ReviewOutcome outcome) {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().outcome(outcome).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @EnumSource(value = ReviewOutcome.class, names = {"REFUND", "KEEP"})
  void shouldAcceptADepositReferenceWithRefundOrKeep(ReviewOutcome outcome) {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().outcome(outcome).depositReference(SOME_DEPOSIT_REFERENCE)
      .build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldAcceptAnOperatorOfOneHundredAndTwentyEightCharacters() {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().operator("o".repeat(128)).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidReviewDecisionRequestProvider.class)
  void shouldRefuseAnInvalidRequest(ReviewDecisionRequest request, String field, String message) {
    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of(field, message));
  }

  @Test
  void shouldAcceptADepositReferenceOfOneHundredAndTwentyEightCharacters() {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().outcome(ReviewOutcome.KEEP)
      .depositReference("d".repeat(128)).build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldRefuseABlankDepositReference() {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().outcome(ReviewOutcome.KEEP).depositReference(" ").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("depositReference", "must not be blank; must not start or end with a space"));
  }

  @Test
  void shouldRefuseADepositReferenceWithALoneSurrogate() {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().outcome(ReviewOutcome.REFUND).depositReference("ref-\ud800")
      .build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("depositReference", "must be well-formed Unicode"));
  }

  @Test
  void shouldRefuseABlankOperator() {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().operator(" ").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("operator", "must not be blank; must not start or end with a space"));
  }

  @Test
  void shouldRefuseAnOperatorWithALoneSurrogate() {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().operator("ops-\ud800").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEqualTo(Map.of("operator", "must be well-formed Unicode"));
  }

  @Test
  void shouldAcceptAnOperatorWithACharacterOutsideTheBasicPlane() {
    // given
    var request = SOME_REVIEW_DECISION_REQUEST.toBuilder().operator("ops-😀").build();

    // when
    var actual = violationsOf(request);

    // then
    assertThat(actual).isEmpty();
  }

  private static Map<String, String> violationsOf(ReviewDecisionRequest request) {
    return VALIDATOR.validate(request).stream()
      .collect(Collectors.toMap(violation -> violation.getPropertyPath().toString(),
        ConstraintViolation::getMessage, (first, second) -> first.compareTo(second) < 0
          ? first + "; " + second
          : second + "; " + first));
  }
}
