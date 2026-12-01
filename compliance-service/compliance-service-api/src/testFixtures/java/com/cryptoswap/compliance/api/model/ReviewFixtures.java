package com.cryptoswap.compliance.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class ReviewFixtures {

  public static final String SOME_IDEMPOTENCY_KEY = "VERIFYING-1";
  public static final String SOME_OPERATOR = "ops-alice";
  public static final String SOME_DOCUMENT_REFERENCE = "support-mail/2026-12-01/passport.pdf";

  public static final ReviewDecisionRequest SOME_REVIEW_DECISION_REQUEST = reviewDecisionRequestBuilder().build();
  public static final KycDocumentLinkRequest SOME_KYC_DOCUMENT_LINK_REQUEST = kycDocumentLinkRequestBuilder()
    .build();

  // A release by ops-alice; a test changes only what matters to it.
  public static ReviewDecisionRequest.ReviewDecisionRequestBuilder reviewDecisionRequestBuilder() {
    return ReviewDecisionRequest.builder()
      .outcome(ReviewOutcome.RELEASE)
      .operator(SOME_OPERATOR);
  }

  // A passport scan from the support mailbox, linked by ops-alice.
  public static KycDocumentLinkRequest.KycDocumentLinkRequestBuilder kycDocumentLinkRequestBuilder() {
    return KycDocumentLinkRequest.builder()
      .documentReference(SOME_DOCUMENT_REFERENCE)
      .operator(SOME_OPERATOR);
  }
}
