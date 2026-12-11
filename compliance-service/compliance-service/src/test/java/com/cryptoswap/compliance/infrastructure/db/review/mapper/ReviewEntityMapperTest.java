package com.cryptoswap.compliance.infrastructure.db.review.mapper;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DEPOSIT_REFERENCE;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_KYC_DOCUMENT_LINK;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.SOME_REVIEW_DECISION;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.reviewDecisionBuilder;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import com.cryptoswap.compliance.infrastructure.db.review.KycDocumentEntity;
import com.cryptoswap.compliance.infrastructure.db.review.ReviewDecisionEntity;
import org.junit.jupiter.api.Test;

class ReviewEntityMapperTest {

  private final ReviewEntityMapper mapper = new ReviewEntityMapperImpl();

  @Test
  void shouldMapADecisionToAnEntityUnderTheSameId() {
    // given
    var expected = new ReviewDecisionEntity();
    expected.setId(SOME_REVIEW_DECISION.id());
    expected.setPublicId(SOME_REVIEW_DECISION.publicId());
    expected.setExchangeId(SOME_REVIEW_DECISION.exchangeId());
    expected.setIdempotencyKey(SOME_REVIEW_DECISION.idempotencyKey());
    expected.setOutcome(SOME_REVIEW_DECISION.outcome());
    expected.setOperator(SOME_REVIEW_DECISION.operator());
    expected.setDecidedAt(SOME_REVIEW_DECISION.decidedAt());

    // when
    var actual = mapper.toEntity(SOME_REVIEW_DECISION);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAnEntityBackToTheSameDecision() {
    // given
    var entity = mapper.toEntity(SOME_REVIEW_DECISION);

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual).isEqualTo(SOME_REVIEW_DECISION);
  }

  @Test
  void shouldMapADecisionWithADepositReferenceBackToTheSameDecision() {
    // given
    var decision = reviewDecisionBuilder().outcome(ReviewOutcome.KEEP).depositReference(SOME_DEPOSIT_REFERENCE)
      .build();
    var entity = mapper.toEntity(decision);

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual).isEqualTo(decision);
  }

  @Test
  void shouldMapALinkToAnEntityUnderTheSameId() {
    // given
    var expected = new KycDocumentEntity();
    expected.setId(SOME_KYC_DOCUMENT_LINK.id());
    expected.setPublicId(SOME_KYC_DOCUMENT_LINK.publicId());
    expected.setExchangeId(SOME_KYC_DOCUMENT_LINK.exchangeId());
    expected.setIdempotencyKey(SOME_KYC_DOCUMENT_LINK.idempotencyKey());
    expected.setDocumentReference(SOME_KYC_DOCUMENT_LINK.documentReference());
    expected.setOperator(SOME_KYC_DOCUMENT_LINK.operator());
    expected.setLinkedAt(SOME_KYC_DOCUMENT_LINK.linkedAt());

    // when
    var actual = mapper.toEntity(SOME_KYC_DOCUMENT_LINK);

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldMapAnEntityBackToTheSameLink() {
    // given
    var entity = mapper.toEntity(SOME_KYC_DOCUMENT_LINK);

    // when
    var actual = mapper.toDomain(entity);

    // then
    assertThat(actual).isEqualTo(SOME_KYC_DOCUMENT_LINK);
  }
}
