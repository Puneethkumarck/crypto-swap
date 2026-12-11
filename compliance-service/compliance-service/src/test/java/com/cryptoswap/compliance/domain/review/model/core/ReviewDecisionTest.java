package com.cryptoswap.compliance.domain.review.model.core;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_RECORDED_AT;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_REVIEW_DECISION;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.reviewDecisionBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class ReviewDecisionTest {

  private record Identity(int idVersion, int publicIdVersion, boolean idsDistinct) {
  }

  @Test
  void shouldRecordWhatTheOperatorDecided() {
    // given
    var expected = new ReviewDecision(UUID.randomUUID(), UUID.randomUUID(), SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY,
      ReviewOutcome.REFUND, SOME_OPERATOR, SOME_RECORDED_AT, null);

    // when
    var actual = ReviewDecision.createNew(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.REFUND, null,
      SOME_OPERATOR, SOME_RECORDED_AT);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldGiveEachNewDecisionTimeBasedIdsOfItsOwn() {
    // given
    var first = ReviewDecision.createNew(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
      SOME_OPERATOR, SOME_RECORDED_AT);

    // when
    var second = ReviewDecision.createNew(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE, null,
      SOME_OPERATOR, SOME_RECORDED_AT);

    // then
    assertThat(new Identity(second.id().version(), second.publicId().version(),
      Stream.of(first.id(), first.publicId(), second.id(), second.publicId()).distinct().count() == 4))
      .isEqualTo(new Identity(1, 1, true));
  }

  @ParameterizedTest
  @CsvSource({
    "RELEASE, ops-alice, true",
    "REFUND, ops-alice, false",
    "RELEASE, ops-bob, false",
    "RELEASE, OPS-ALICE, false"})
  void shouldBeTheSameDecisionOnlyForTheSameOutcomeAndOperator(ReviewOutcome outcome, String operator,
    boolean expected) {
    // when
    var actual = SOME_REVIEW_DECISION.isSameDecision(outcome, null, operator);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource(nullValues = "none", value = {
    "ref-1, ref-1, true",
    "ref-1, ref-2, false",
    "ref-1, none, false",
    "none, ref-1, false",
    "none, none, true"})
  void shouldBeTheSameDecisionOnlyForTheSameDepositReference(String onRecord, String requested, boolean expected) {
    // given
    var decision = reviewDecisionBuilder().outcome(ReviewOutcome.REFUND).depositReference(onRecord).build();

    // when
    var actual = decision.isSameDecision(ReviewOutcome.REFUND, requested, SOME_OPERATOR);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRecordTheDepositReferenceOfADecision() {
    // when
    var actual = ReviewDecision.createNew(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.KEEP, "ref-1",
      SOME_OPERATOR, SOME_RECORDED_AT);

    // then
    assertThat(actual.depositReference()).isEqualTo("ref-1");
  }

  @ParameterizedTest
  @MethodSource("decisionsWithAMissingField")
  void shouldRefuseADecisionWithAMissingField(ReviewDecision.ReviewDecisionBuilder builder, String field) {
    // when / then
    assertThatThrownBy(builder::build)
      .isInstanceOf(NullPointerException.class)
      .hasMessage(field);
  }

  private static Stream<Arguments> decisionsWithAMissingField() {
    return Stream.of(
      Arguments.of(SOME_REVIEW_DECISION.toBuilder().id(null), "id"),
      Arguments.of(SOME_REVIEW_DECISION.toBuilder().publicId(null), "publicId"),
      Arguments.of(SOME_REVIEW_DECISION.toBuilder().exchangeId(null), "exchangeId"),
      Arguments.of(SOME_REVIEW_DECISION.toBuilder().idempotencyKey(null), "idempotencyKey"),
      Arguments.of(SOME_REVIEW_DECISION.toBuilder().outcome(null), "outcome"),
      Arguments.of(SOME_REVIEW_DECISION.toBuilder().operator(null), "operator"),
      Arguments.of(SOME_REVIEW_DECISION.toBuilder().decidedAt(null), "decidedAt"));
  }
}
