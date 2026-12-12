package com.cryptoswap.compliance.application.controller.record;

import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DEPOSIT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_KYC_DOCUMENT_LINK_REQUEST;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_REVIEW_DECISION_REQUEST;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.reviewDecisionRequestBuilder;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.SOME_SCREENED_AT;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.depositScreeningBuilder;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.kycDocumentLinkBuilder;
import static com.cryptoswap.compliance.test.fixtures.ReviewRecordFixtures.reviewDecisionBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.IdempotencyKey;
import com.cryptoswap.compliance.api.model.InvalidKycDocumentLinkRequestProvider;
import com.cryptoswap.compliance.api.model.InvalidReviewDecisionRequestProvider;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.api.model.ReviewOutcome;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.compliance.application.controller.ErrorCodes;
import com.cryptoswap.compliance.domain.review.ReviewRecordRepository;
import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class InternalComplianceRecordControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String PATH = "/internal/v1/compliance-records/";
  private static final String INVALID = "The request is invalid";

  private record Recorded(int status, List<ReviewOutcome> decisions, List<String> documents) {
  }

  private final ComplianceRecordRepository complianceRecord;
  private final ReviewRecordRepository reviewRecord;

  @Autowired
  InternalComplianceRecordControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    ComplianceRecordRepository complianceRecord, ReviewRecordRepository reviewRecord) {
    super(objectMapper, mockMvc);
    this.complianceRecord = complianceRecord;
    this.reviewRecord = reviewRecord;
  }

  @Test
  void shouldAnswerWithTheScreeningsAndTheReviewOldestFirst() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var address = complianceRecord.save(addressScreeningBuilder().exchangeId(exchangeId)
      .result(com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult.CLEAR)
      .decision(com.cryptoswap.compliance.domain.screening.model.core.Decision.PROCEED).build());
    var later = complianceRecord.saveDeposit(depositScreeningBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":2").screenedAt(SOME_SCREENED_AT.plusSeconds(60)).build());
    var earlier = complianceRecord.saveDeposit(depositScreeningBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":1").build());
    reviewRecord.saveDecision(reviewDecisionBuilder().exchangeId(exchangeId).idempotencyKey("REVIEW-2")
      .outcome(com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome.REFUND)
      .depositReference(SOME_DEPOSIT_REFERENCE)
      .decidedAt(SOME_SCREENED_AT.plusSeconds(120)).build());
    reviewRecord.saveDecision(reviewDecisionBuilder().exchangeId(exchangeId).idempotencyKey("REVIEW-1")
      .decidedAt(SOME_SCREENED_AT.plusSeconds(90)).build());
    reviewRecord.saveKycDocument(kycDocumentLinkBuilder().exchangeId(exchangeId).idempotencyKey("KYC-1")
      .linkedAt(SOME_SCREENED_AT.plusSeconds(30)).build());
    var expected = new ComplianceRecordResponse(exchangeId,
      List.of(new ComplianceRecordResponse.RecipientAddressScreening(Asset.USDT, address.address(),
        ScreeningResult.CLEAR, Decision.PROCEED, SOME_SCREENED_AT, address.reference())),
      List.of(depositOf(earlier.reference(), earlier.transaction().depositAddress(), SOME_SCREENED_AT),
        depositOf(later.reference(), later.transaction().depositAddress(), SOME_SCREENED_AT.plusSeconds(60))),
      List.of(new ComplianceRecordResponse.ReviewDecision("REVIEW-1", ReviewOutcome.RELEASE, SOME_OPERATOR,
        SOME_SCREENED_AT.plusSeconds(90)),
        new ComplianceRecordResponse.ReviewDecision("REVIEW-2", ReviewOutcome.REFUND, SOME_OPERATOR,
          SOME_SCREENED_AT.plusSeconds(120), SOME_DEPOSIT_REFERENCE)),
      List.of(new ComplianceRecordResponse.KycDocument("KYC-1", SOME_DOCUMENT_REFERENCE, SOME_OPERATOR,
        SOME_SCREENED_AT.plusSeconds(30))));

    // when
    var result = mockMvc.perform(get(PATH + exchangeId)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, ComplianceRecordResponse.class)).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(expected);
  }

  @Test
  void shouldAnswerWithEmptyListsForAnExchangeWithNothingOnRecord() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = mockMvc.perform(get(PATH + exchangeId)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseReader.read(result, ComplianceRecordResponse.class))
      .isEqualTo(new ComplianceRecordResponse(exchangeId, List.of(), List.of(), List.of(), List.of()));
  }

  @Test
  void shouldRefuseAPathThatIsNotAnExchangeId() throws Exception {
    // when
    var result = mockMvc.perform(get(PATH + "not-a-uuid")).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of("exchangeId", List.of("is not a valid value")));
  }

  @ParameterizedTest
  @EnumSource(value = ReviewOutcome.class, names = {"RELEASE", "REFUND"})
  void shouldRecordAReviewDecision(ReviewOutcome outcome) throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var request = reviewDecisionRequestBuilder().outcome(outcome).build();
    var expected = new ReviewDecisionResponse(exchangeId, SOME_IDEMPOTENCY_KEY, outcome, SOME_OPERATOR,
      Instant.EPOCH);

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, request);

    // then
    var answer = responseReader.read(result, ReviewDecisionResponse.class);
    assertThat(answer).usingRecursiveComparison().ignoringFields("decidedAt").isEqualTo(expected);
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(201, List.of(outcome), List.of()));
  }

  @ParameterizedTest
  @EnumSource(value = ReviewOutcome.class, names = {"REFUND", "KEEP"})
  void shouldRecordADecisionOnADeposit(ReviewOutcome outcome) throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var request = reviewDecisionRequestBuilder().outcome(outcome).depositReference(SOME_DEPOSIT_REFERENCE).build();
    var expected = new ReviewDecisionResponse(exchangeId, SOME_IDEMPOTENCY_KEY, outcome, SOME_OPERATOR,
      Instant.EPOCH, SOME_DEPOSIT_REFERENCE);

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, request);

    // then
    var answer = responseReader.read(result, ReviewDecisionResponse.class);
    assertThat(answer).usingRecursiveComparison().ignoringFields("decidedAt").isEqualTo(expected);
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(201, List.of(outcome), List.of()));
  }

  @Test
  void shouldRefuseAKeyReusedForAnotherDeposit() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var first = reviewDecisionRequestBuilder().outcome(ReviewOutcome.REFUND).depositReference(SOME_DEPOSIT_REFERENCE)
      .build();
    recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, first);
    var another = first.toBuilder().depositReference(exchangeId + ":Xab12cd34ef:SCREENING:2").build();

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, another);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "Idempotency key %s of Exchange %s is on record for another review decision"
        .formatted(SOME_IDEMPOTENCY_KEY, exchangeId));
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(422, List.of(ReviewOutcome.REFUND), List.of()));
  }

  @Test
  void shouldAnswerARetriedDecisionWithTheOneOnRecord() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var first = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_REVIEW_DECISION_REQUEST);

    // when
    var retry = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_REVIEW_DECISION_REQUEST);

    // then
    assertThat(responseReader.read(retry, ReviewDecisionResponse.class))
      .isEqualTo(responseReader.read(first, ReviewDecisionResponse.class));
    assertThat(recordedFor(exchangeId, retry))
      .isEqualTo(new Recorded(200, List.of(ReviewOutcome.RELEASE), List.of()));
  }

  @Test
  void shouldRefuseAKeyReusedForAnotherDecision() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_REVIEW_DECISION_REQUEST);
    var refund = reviewDecisionRequestBuilder().outcome(ReviewOutcome.REFUND).build();

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, refund);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "Idempotency key %s of Exchange %s is on record for another review decision"
        .formatted(SOME_IDEMPOTENCY_KEY, exchangeId));
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(422, List.of(ReviewOutcome.RELEASE), List.of()));
  }

  @Test
  void shouldRefuseAKeyReusedByAnotherOperator() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_REVIEW_DECISION_REQUEST);

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY,
      reviewDecisionRequestBuilder().operator("ops-bob").build());

    // then
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(422, List.of(ReviewOutcome.RELEASE), List.of()));
  }

  @Test
  void shouldRecordTheSameKeyUnderAnotherExchange() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    recordDecision(UUID.randomUUID(), SOME_IDEMPOTENCY_KEY, SOME_REVIEW_DECISION_REQUEST);

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY,
      reviewDecisionRequestBuilder().outcome(ReviewOutcome.REFUND).build());

    // then
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(201, List.of(ReviewOutcome.REFUND), List.of()));
  }

  @Test
  void shouldRecordASecondReviewOfOneExchangeUnderAnotherKey() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    recordDecision(exchangeId, "REVIEW-1", SOME_REVIEW_DECISION_REQUEST);

    // when
    var result = recordDecision(exchangeId, "REVIEW-2",
      reviewDecisionRequestBuilder().outcome(ReviewOutcome.REFUND).build());

    // then
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(201, List.of(ReviewOutcome.RELEASE, ReviewOutcome.REFUND), List.of()));
  }

  @Test
  void shouldLinkAKycDocument() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var expected = new KycDocumentLinkResponse(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
      SOME_OPERATOR, Instant.EPOCH);

    // when
    var result = linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST);

    // then
    assertThat(responseReader.read(result, KycDocumentLinkResponse.class)).usingRecursiveComparison()
      .ignoringFields("linkedAt").isEqualTo(expected);
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(201, List.of(), List.of(SOME_DOCUMENT_REFERENCE)));
  }

  @Test
  void shouldAnswerARetriedLinkWithTheOneOnRecord() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var first = linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST);

    // when
    var retry = linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST);

    // then
    assertThat(responseReader.read(retry, KycDocumentLinkResponse.class))
      .isEqualTo(responseReader.read(first, KycDocumentLinkResponse.class));
    assertThat(recordedFor(exchangeId, retry))
      .isEqualTo(new Recorded(200, List.of(), List.of(SOME_DOCUMENT_REFERENCE)));
  }

  @Test
  void shouldRefuseAKeyReusedForAnotherDocument() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST);
    var another = SOME_KYC_DOCUMENT_LINK_REQUEST.toBuilder()
      .documentReference("support-mail/2026-12-01/utility-bill.pdf").build();

    // when
    var result = linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY, another);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "Idempotency key %s of Exchange %s is on record for another KYC document link"
        .formatted(SOME_IDEMPOTENCY_KEY, exchangeId));
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(422, List.of(), List.of(SOME_DOCUMENT_REFERENCE)));
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidReviewDecisionRequestProvider.class)
  void shouldRefuseAnInvalidReviewDecision(ReviewDecisionRequest request, String field, String message)
    throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, request);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of(field, List.of(message)));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @Test
  void shouldRefuseAnOutcomeThatIsNotAReviewOutcome() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = postWithKey(PATH + exchangeId + "/review-decisions", SOME_IDEMPOTENCY_KEY, """
      {"outcome": "APPROVE", "operator": "ops-alice"}
      """);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request body cannot be read");
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @Test
  void shouldRefuseAnOperatorWithALoneSurrogate() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = postWithKey(PATH + exchangeId + "/review-decisions", SOME_IDEMPOTENCY_KEY, """
      {"outcome": "RELEASE", "operator": "ops-\\ud800"}
      """);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of("operator", List.of("must be well-formed Unicode")));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @Test
  void shouldRefuseADocumentReferenceWithALoneSurrogate() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = postWithKey(PATH + exchangeId + "/kyc-documents", SOME_IDEMPOTENCY_KEY, """
      {"documentReference": "passport-\\udc00.pdf", "operator": "ops-alice"}
      """);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of("documentReference", List.of("must be well-formed Unicode")));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidKycDocumentLinkRequestProvider.class)
  void shouldRefuseAnInvalidKycDocumentLink(KycDocumentLinkRequest request, String field, String message)
    throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY, request);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of(field, List.of(message)));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @Test
  void shouldRefuseABlankOperator() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = recordDecision(exchangeId, SOME_IDEMPOTENCY_KEY, reviewDecisionRequestBuilder().operator(" ").build());

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of("operator", List.of("must not be blank", "must not start or end with a space")));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @Test
  void shouldRefuseABlankDocumentReference() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = linkKycDocument(exchangeId, SOME_IDEMPOTENCY_KEY,
      SOME_KYC_DOCUMENT_LINK_REQUEST.toBuilder().documentReference(" ").build());

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of("documentReference", List.of("must not be blank", "must not start or end with a space")));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/review-decisions", "/kyc-documents"})
  void shouldRefuseARequestWithoutAnIdempotencyKey(String route) throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = mockMvc.perform(post(PATH + exchangeId + route).contentType(MediaType.APPLICATION_JSON)
      .content("""
        {"outcome": "RELEASE", "documentReference": "passport.pdf", "operator": "ops-alice"}
        """)).andReturn();

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of(IdempotencyKey.HEADER, List.of("is required")));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"ab", "abcdefghij-abcdefghij-abcdefghij-abcd", "review 1", "révision-1"})
  void shouldRefuseAnIdempotencyKeyThatIsNotThreeToThirtySixVisibleAsciiCharacters(String key) throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = linkKycDocument(exchangeId, key, SOME_KYC_DOCUMENT_LINK_REQUEST);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of(IdempotencyKey.HEADER, List.of(IdempotencyKey.MESSAGE)));
    assertThat(recordedFor(exchangeId, result)).isEqualTo(new Recorded(400, List.of(), List.of()));
  }

  @Test
  void shouldAcceptAnIdempotencyKeyOfThirtySixCharacters() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    var result = recordDecision(exchangeId, exchangeId.toString(), SOME_REVIEW_DECISION_REQUEST);

    // then
    assertThat(recordedFor(exchangeId, result))
      .isEqualTo(new Recorded(201, List.of(ReviewOutcome.RELEASE), List.of()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/review-decisions", "/kyc-documents"})
  void shouldRefuseAReviewPathThatIsNotAnExchangeId(String route) throws Exception {
    // when
    var result = postWithKey(PATH + "not-a-uuid" + route, SOME_IDEMPOTENCY_KEY, """
      {"outcome": "RELEASE", "documentReference": "passport.pdf", "operator": "ops-alice"}
      """);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, INVALID,
      Map.of("exchangeId", List.of("is not a valid value")));
  }

  private MvcResult recordDecision(UUID exchangeId, String key, ReviewDecisionRequest request) throws Exception {
    return postWithKey(PATH + exchangeId + "/review-decisions", key, objectMapper.writeValueAsString(request));
  }

  private MvcResult linkKycDocument(UUID exchangeId, String key, KycDocumentLinkRequest request) throws Exception {
    return postWithKey(PATH + exchangeId + "/kyc-documents", key, objectMapper.writeValueAsString(request));
  }

  private MvcResult postWithKey(String path, String key, String body) throws Exception {
    return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).header(IdempotencyKey.HEADER, key)
      .content(body)).andReturn();
  }

  private Recorded recordedFor(UUID exchangeId, MvcResult result) {
    return new Recorded(result.getResponse().getStatus(),
      reviewRecord.findDecisionsByExchangeId(exchangeId).stream()
        .map(decision -> ReviewOutcome.valueOf(decision.outcome().name())).toList(),
      reviewRecord.findKycDocumentsByExchangeId(exchangeId).stream()
        .map(KycDocumentLink::documentReference).toList());
  }

  private static ComplianceRecordResponse.DepositScreening depositOf(String reference, String depositAddress,
    Instant screenedAt) {
    return new ComplianceRecordResponse.DepositScreening(reference, Asset.USDT, depositAddress,
      com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_TRANSACTION_HASH, new BigDecimal("250.125"),
      ScreeningResult.FLAGGED, Decision.HOLD, screenedAt);
  }
}
