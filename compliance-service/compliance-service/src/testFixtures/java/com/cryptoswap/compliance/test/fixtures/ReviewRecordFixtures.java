package com.cryptoswap.compliance.test.fixtures;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import lombok.Builder;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@NoArgsConstructor(access = PRIVATE)
public final class ReviewRecordFixtures {

  public static final Instant SOME_RECORDED_AT = Instant.parse("2026-12-01T09:30:00.123456Z");

  public static final ReviewDecision SOME_REVIEW_DECISION = reviewDecisionBuilder().build();
  public static final KycDocumentLink SOME_KYC_DOCUMENT_LINK = kycDocumentLinkBuilder().build();

  public static ReviewDecisionBuilder reviewDecisionBuilder() {
    return newReviewDecision()
      .exchangeId(SOME_EXCHANGE_ID)
      .idempotencyKey(SOME_IDEMPOTENCY_KEY)
      .outcome(ReviewOutcome.RELEASE)
      .operator(SOME_OPERATOR)
      .decidedAt(SOME_RECORDED_AT);
  }

  public static KycDocumentLinkBuilder kycDocumentLinkBuilder() {
    return newKycDocumentLink()
      .exchangeId(SOME_EXCHANGE_ID)
      .idempotencyKey(SOME_IDEMPOTENCY_KEY)
      .documentReference(SOME_DOCUMENT_REFERENCE)
      .operator(SOME_OPERATOR)
      .linkedAt(SOME_RECORDED_AT);
  }

  @Builder(builderMethodName = "newReviewDecision", builderClassName = "ReviewDecisionBuilder")
  private static ReviewDecision reviewDecision(UUID exchangeId, String idempotencyKey, ReviewOutcome outcome,
    @Nullable String depositReference, String operator, Instant decidedAt) {
    return ReviewDecision.createNew(exchangeId, idempotencyKey, outcome, depositReference, operator, decidedAt);
  }

  @Builder(builderMethodName = "newKycDocumentLink", builderClassName = "KycDocumentLinkBuilder")
  private static KycDocumentLink kycDocumentLink(UUID exchangeId, String idempotencyKey, String documentReference,
    String operator, Instant linkedAt) {
    return KycDocumentLink.createNew(exchangeId, idempotencyKey, documentReference, operator, linkedAt);
  }
}
