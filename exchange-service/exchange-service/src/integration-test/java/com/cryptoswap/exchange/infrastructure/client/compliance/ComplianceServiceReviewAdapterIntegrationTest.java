package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.complianceApiError;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exchange.ComplianceReviewRecorder;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentLink;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

class ComplianceServiceReviewAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String SOME_DOCUMENT = "kyc/passport-1.pdf";

  private final ComplianceReviewRecorder recorder;

  @Autowired
  ComplianceServiceReviewAdapterIntegrationTest(ObjectMapper objectMapper, ComplianceReviewRecorder recorder) {
    super(objectMapper);
    this.recorder = recorder;
  }

  @ParameterizedTest
  @EnumSource(ReviewOutcome.class)
  void shouldRecordTheDecisionWithTheOperatorAndTheKey(ReviewOutcome outcome) {
    // given
    complianceService.review().recordsReview(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, new ReviewDecisionRequest(
      com.cryptoswap.compliance.api.model.ReviewOutcome.valueOf(outcome.name()), ALICE_USER.name()));

    // when / then
    assertThatNoException().isThrownBy(
      () -> recorder.recordReviewDecision(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, outcome, ALICE_USER));
    assertThat(complianceService.review().reviewCalls(SOME_EXCHANGE_ID)).isEqualTo(1);
  }

  @ParameterizedTest
  @EnumSource(value = CooldownReviewAction.Kind.class, names = {"REFUND", "KEEP"})
  void shouldRecordACooldownDepositDecisionNamingTheDeposit(CooldownReviewAction.Kind outcome) {
    // given
    var reference = SOME_EXCHANGE_ID + ":Xab12cd34ef:SCREENING:1";
    complianceService.review().recordsReview(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, new ReviewDecisionRequest(
      com.cryptoswap.compliance.api.model.ReviewOutcome.valueOf(outcome.name()), ALICE_USER.name(), reference));

    // when / then
    assertThatNoException().isThrownBy(() -> recorder.recordCooldownDepositDecision(SOME_EXCHANGE_ID,
      SOME_REVIEW_KEY, outcome, reference, ALICE_USER));
    assertThat(complianceService.review().reviewCalls(SOME_EXCHANGE_ID)).isEqualTo(1);
  }

  @Test
  void shouldRefuseAKeyComplianceServiceHoldsForTheOtherDecision() {
    // given
    complianceService.review().refusesReview(SOME_EXCHANGE_ID, 422,
      complianceApiError("CSW-CMP-0008", "Unprocessable Entity"));

    // when / then
    assertThatThrownBy(
      () -> recorder.recordReviewDecision(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, ReviewOutcome.RELEASE, ALICE_USER))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("The Idempotency-Key %s was already used in compliance-service for a different request"
        .formatted(SOME_REVIEW_KEY));
  }

  @Test
  void shouldBeUnavailableWhenComplianceServiceFails() {
    // given
    complianceService.review().refusesReview(SOME_EXCHANGE_ID, 503,
      complianceApiError("CSW-CMP-0503", "Service Unavailable"));

    // when / then
    assertThatThrownBy(
      () -> recorder.recordReviewDecision(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, ReviewOutcome.REFUND, ALICE_USER))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("compliance-service answered 503");
    assertThat(complianceService.review().reviewCalls(SOME_EXCHANGE_ID)).isEqualTo(3);
  }

  @Test
  void shouldRefuseTheAnswerOfAnotherExchange() {
    // given
    complianceService.review().answersReview(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, new ReviewDecisionRequest(
      com.cryptoswap.compliance.api.model.ReviewOutcome.RELEASE, ALICE_USER.name()), OTHER_EXCHANGE_ID);

    // when / then
    assertThatThrownBy(
      () -> recorder.recordReviewDecision(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, ReviewOutcome.RELEASE, ALICE_USER))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service gave an answer that cannot be used: the answer of another Exchange");
  }

  @Test
  void shouldLinkTheDocumentWithTheOperatorAndTheKey() {
    // given
    complianceService.review().linksKyc(SOME_EXCHANGE_ID, SOME_REVIEW_KEY,
      new KycDocumentLinkRequest(SOME_DOCUMENT, ALICE_USER.name()));

    // when
    var actual = recorder.linkKycDocument(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, SOME_DOCUMENT, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(new KycDocumentLink(SOME_EXCHANGE_ID, SOME_DOCUMENT, ALICE_USER.name(),
      Instant.parse("2026-12-08T10:00:00Z")));
    assertThat(complianceService.review().kycCalls(SOME_EXCHANGE_ID)).isEqualTo(1);
  }

  @Test
  void shouldRefuseAKeyComplianceServiceHoldsForAnotherDocument() {
    // given
    complianceService.review().refusesKyc(SOME_EXCHANGE_ID, 422,
      complianceApiError("CSW-CMP-0008", "Unprocessable Entity"));

    // when / then
    assertThatThrownBy(() -> recorder.linkKycDocument(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, SOME_DOCUMENT, ALICE_USER))
      .isInstanceOf(IdempotencyException.class);
  }

  @Test
  void shouldFailWhenComplianceServiceRefusesTheLink() {
    // given
    complianceService.review().refusesKyc(SOME_EXCHANGE_ID, 404, complianceApiError("CSW-CMP-0003", "Not Found"));

    // when / then
    assertThatThrownBy(() -> recorder.linkKycDocument(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, SOME_DOCUMENT, ALICE_USER))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("compliance-service refused the call with 404 CSW-CMP-0003");
    assertThat(complianceService.review().kycCalls(SOME_EXCHANGE_ID)).isEqualTo(1);
  }
}
