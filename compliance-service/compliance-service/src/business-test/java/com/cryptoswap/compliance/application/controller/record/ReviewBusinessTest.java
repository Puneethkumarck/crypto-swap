package com.cryptoswap.compliance.application.controller.record;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_KYC_DOCUMENT_LINK_REQUEST;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_REVIEW_DECISION_REQUEST;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.reviewDecisionRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.compliance.BusinessTest;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ReviewOutcome;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

// exchange-service's Ops Console records an operator's review in compliance-service before it applies it, and reads
// the compliance record back, all through compliance-service-client.
class ReviewBusinessTest extends BusinessTest {

  private static final String REVIEW_KEY = "VERIFYING-1";
  private static final String KYC_KEY = "KYC-1";

  // The compliance record without the times the service takes from its own clock.
  private record RecordSeen(List<String> screenings, List<String> decisions, List<String> documents) {

    static RecordSeen of(ComplianceRecordResponse response) {
      return new RecordSeen(
        response.recipientAddressScreenings().stream()
          .map(screening -> screening.address() + " " + screening.result() + " " + screening.decision()).toList(),
        response.reviewDecisions().stream()
          .map(decision -> decision.idempotencyKey() + " " + decision.outcome() + " " + decision.operator()).toList(),
        response.kycDocuments().stream()
          .map(link -> link.idempotencyKey() + " " + link.documentReference() + " " + link.operator()).toList());
    }
  }

  private record Refusal(int httpStatus, Optional<String> code) {
  }

  @Autowired
  ReviewBusinessTest(@LocalServerPort int port) {
    super(port);
  }

  @Test
  void shouldKeepTheReviewInTheComplianceRecordBesideTheScreening() {
    // given
    var exchangeId = UUID.randomUUID();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(false, "LOW"));
    client.screenRecipientAddress(recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .asset(Asset.USDT).address(SOME_ETH_ADDRESS).build());
    client.recordReviewDecision(exchangeId, REVIEW_KEY, SOME_REVIEW_DECISION_REQUEST);
    client.linkKycDocument(exchangeId, KYC_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST);
    var expected = new RecordSeen(
      List.of(SOME_ETH_ADDRESS + " " + ScreeningResult.CLEAR + " " + Decision.PROCEED),
      List.of(REVIEW_KEY + " " + ReviewOutcome.RELEASE + " " + SOME_OPERATOR),
      List.of(KYC_KEY + " " + SOME_DOCUMENT_REFERENCE + " " + SOME_OPERATOR));

    // when
    var actual = client.getComplianceRecord(exchangeId);

    // then
    assertThat(RecordSeen.of(actual)).isEqualTo(expected);
  }

  @Test
  void shouldRecordARetriedDecisionOnce() {
    // given
    var exchangeId = UUID.randomUUID();
    var first = client.recordReviewDecision(exchangeId, REVIEW_KEY, SOME_REVIEW_DECISION_REQUEST);

    // when
    var retry = client.recordReviewDecision(exchangeId, REVIEW_KEY, SOME_REVIEW_DECISION_REQUEST);

    // then
    assertThat(retry).isEqualTo(first);
    assertThat(client.getComplianceRecord(exchangeId).reviewDecisions())
      .containsExactly(new ComplianceRecordResponse.ReviewDecision(REVIEW_KEY, ReviewOutcome.RELEASE, SOME_OPERATOR,
        first.decidedAt()));
  }

  @Test
  void shouldRefuseAKeyReusedForAnotherDecision() {
    // given
    var exchangeId = UUID.randomUUID();
    var release = client.recordReviewDecision(exchangeId, REVIEW_KEY, SOME_REVIEW_DECISION_REQUEST);
    var refund = reviewDecisionRequestBuilder().outcome(ReviewOutcome.REFUND).build();

    // when
    var thrown = catchThrowableOfType(ComplianceServiceException.class,
      () -> client.recordReviewDecision(exchangeId, REVIEW_KEY, refund));

    // then
    assertThat(new Refusal(thrown.httpStatus(), thrown.error().map(error -> error.code())))
      .isEqualTo(new Refusal(422, Optional.of("CSW-CMP-0008")));
    assertThat(client.getComplianceRecord(exchangeId).reviewDecisions())
      .containsExactly(new ComplianceRecordResponse.ReviewDecision(REVIEW_KEY, ReviewOutcome.RELEASE, SOME_OPERATOR,
        release.decidedAt()));
  }

  @Test
  void shouldLinkARetriedDocumentOnce() {
    // given
    var exchangeId = UUID.randomUUID();
    var first = client.linkKycDocument(exchangeId, KYC_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST);

    // when
    var retry = client.linkKycDocument(exchangeId, KYC_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST);

    // then
    assertThat(retry).isEqualTo(first);
    assertThat(client.getComplianceRecord(exchangeId).kycDocuments())
      .containsExactly(new ComplianceRecordResponse.KycDocument(KYC_KEY, SOME_DOCUMENT_REFERENCE, SOME_OPERATOR,
        first.linkedAt()));
  }
}
