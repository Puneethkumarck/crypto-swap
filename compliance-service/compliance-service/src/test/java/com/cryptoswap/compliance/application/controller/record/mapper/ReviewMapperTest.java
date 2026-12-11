package com.cryptoswap.compliance.application.controller.record.mapper;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DEPOSIT_REFERENCE;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_KYC_DOCUMENT_LINK;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.reviewDecisionBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ReviewMapperTest {

  private final ReviewMapper mapper = new ReviewMapperImpl();

  @Test
  void shouldMapEveryContractOutcomeToTheDomainOutcomeOfTheSameName() {
    // when
    var actual = Arrays.stream(com.cryptoswap.compliance.api.model.ReviewOutcome.values()).map(mapper::toDomain)
      .toList();

    // then
    assertThat(actual).containsExactly(ReviewOutcome.RELEASE, ReviewOutcome.REFUND, ReviewOutcome.KEEP);
  }

  @ParameterizedTest
  @EnumSource(ReviewOutcome.class)
  void shouldAnswerWithTheDecisionOnRecordWithoutItsIds(ReviewOutcome outcome) {
    // given
    var decision = reviewDecisionBuilder().outcome(outcome).build();
    var expected = new ReviewDecisionResponse(decision.exchangeId(), decision.idempotencyKey(),
      com.cryptoswap.compliance.api.model.ReviewOutcome.valueOf(outcome.name()), decision.operator(),
      decision.decidedAt());

    // when
    var actual = mapper.toResponse(decision);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAnswerWithTheDepositReferenceOfTheDecision() {
    // given
    var decision = reviewDecisionBuilder().outcome(ReviewOutcome.KEEP).depositReference(SOME_DEPOSIT_REFERENCE)
      .build();
    var expected = new ReviewDecisionResponse(decision.exchangeId(), decision.idempotencyKey(),
      com.cryptoswap.compliance.api.model.ReviewOutcome.KEEP, decision.operator(), decision.decidedAt(),
      SOME_DEPOSIT_REFERENCE);

    // when
    var actual = mapper.toResponse(decision);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAnswerWithTheLinkOnRecordWithoutItsIds() {
    // given
    var expected = new KycDocumentLinkResponse(SOME_KYC_DOCUMENT_LINK.exchangeId(),
      SOME_KYC_DOCUMENT_LINK.idempotencyKey(), SOME_KYC_DOCUMENT_LINK.documentReference(),
      SOME_KYC_DOCUMENT_LINK.operator(), SOME_KYC_DOCUMENT_LINK.linkedAt());

    // when
    var actual = mapper.toResponse(SOME_KYC_DOCUMENT_LINK);

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
