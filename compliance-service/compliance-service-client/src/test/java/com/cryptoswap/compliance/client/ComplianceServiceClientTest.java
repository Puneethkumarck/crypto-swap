package com.cryptoswap.compliance.client;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_DOCUMENT_REFERENCE;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_IDEMPOTENCY_KEY;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_KYC_DOCUMENT_LINK_REQUEST;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_OPERATOR;
import static com.cryptoswap.compliance.api.model.ReviewFixtures.SOME_REVIEW_DECISION_REQUEST;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.api.model.ReviewOutcome;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// The client a service gets from the auto-configuration, against compliance-service on WireMock.
class ComplianceServiceClientTest {

  private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());
  private static final String PATH = "/internal/v1/screenings/recipient-address";
  private static final String REQUEST_BODY = """
    {"exchangeId": "%s", "asset": "USDT", "address": "%s"}
    """.formatted(SOME_EXCHANGE_ID, SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST.address());
  private static final String REVIEW_DECISIONS_PATH = "/internal/v1/compliance-records/" + SOME_EXCHANGE_ID
    + "/review-decisions";
  private static final String DECISION_BODY = """
    {"exchangeId": "%s", "decision": "REFUSE"}
    """.formatted(SOME_EXCHANGE_ID);

  private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ComplianceServiceClientAutoConfiguration.class));

  private record Failure(int httpStatus, Optional<ApiError> error, String message) {

    static Failure of(ComplianceServiceException exception) {
      return new Failure(exception.httpStatus(), exception.error(), String.valueOf(exception.getMessage()));
    }
  }

  @BeforeAll
  static void startServer() {
    SERVER.start();
  }

  @AfterAll
  static void stopServer() {
    SERVER.stop();
  }

  @BeforeEach
  void resetServer() {
    SERVER.resetAll();
  }

  @Test
  void shouldReturnTheDecisionWithoutSendingACredential() {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH))
      .withHeader("Authorization", absent())
      .withRequestBody(equalToJson(REQUEST_BODY))
      .willReturn(okJson(DECISION_BODY)));

    // when
    var actual = screenWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new ScreeningDecisionResponse(SOME_EXCHANGE_ID, Decision.REFUSE));
  }

  @Test
  void shouldReturnTheComplianceRecordWithoutSendingACredential() {
    // given
    SERVER.stubFor(get(urlEqualTo("/internal/v1/compliance-records/" + SOME_EXCHANGE_ID))
      .withHeader("Authorization", absent())
      .willReturn(okJson("""
        {"exchangeId": "%1$s",
         "recipientAddressScreenings": [{"asset": "USDT", "address": "0xabc", "result": "CLEAR",
           "decision": "PROCEED", "screenedAt": "2026-11-30T10:15:30.123456Z"}],
         "depositScreenings": [{"reference": "%1$s:DEPOSIT", "asset": "USDT", "depositAddress": "0xdef",
           "transactionHash": "0x123", "amount": 250.125, "result": "FLAGGED", "decision": "HOLD",
           "screenedAt": "2026-11-30T11:15:30Z"}],
         "reviewDecisions": [{"idempotencyKey": "VERIFYING-1", "outcome": "RELEASE", "operator": "ops-alice",
           "decidedAt": "2026-11-30T12:15:30Z"}],
         "kycDocuments": [{"idempotencyKey": "KYC-1", "documentReference": "passport.pdf", "operator": "ops-bob",
           "linkedAt": "2026-11-30T12:00:00Z"}]}
        """.formatted(SOME_EXCHANGE_ID))));
    var expected = new ComplianceRecordResponse(SOME_EXCHANGE_ID,
      List.of(new ComplianceRecordResponse.RecipientAddressScreening(Asset.USDT, "0xabc", ScreeningResult.CLEAR,
        Decision.PROCEED, Instant.parse("2026-11-30T10:15:30.123456Z"))),
      List.of(new ComplianceRecordResponse.DepositScreening(SOME_EXCHANGE_ID + ":DEPOSIT", Asset.USDT, "0xdef",
        "0x123", new BigDecimal("250.125"), ScreeningResult.FLAGGED, Decision.HOLD,
        Instant.parse("2026-11-30T11:15:30Z"))),
      List.of(new ComplianceRecordResponse.ReviewDecision("VERIFYING-1", ReviewOutcome.RELEASE, "ops-alice",
        Instant.parse("2026-11-30T12:15:30Z"))),
      List.of(new ComplianceRecordResponse.KycDocument("KYC-1", "passport.pdf", "ops-bob",
        Instant.parse("2026-11-30T12:00:00Z"))));

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(), client -> client.getComplianceRecord(SOME_EXCHANGE_ID));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldThrowTheApiErrorOfARefusedRecordRead() {
    // given
    SERVER.stubFor(get(urlEqualTo("/internal/v1/compliance-records/" + SOME_EXCHANGE_ID))
      .willReturn(aResponse().withStatus(503).withBody("unavailable")));

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(), client -> Failure.of(catchThrowableOfType(
      ComplianceServiceException.class, () -> client.getComplianceRecord(SOME_EXCHANGE_ID))));

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new Failure(503, Optional.empty(), "compliance-service answered 503"));
  }

  @Test
  void shouldRecordAReviewDecisionUnderItsIdempotencyKeyWithoutSendingACredential() {
    // given
    SERVER.stubFor(post(urlEqualTo(REVIEW_DECISIONS_PATH))
      .withHeader("Authorization", absent())
      .withHeader("Idempotency-Key", equalTo(SOME_IDEMPOTENCY_KEY))
      .withRequestBody(equalToJson("""
        {"outcome": "RELEASE", "operator": "ops-alice"}
        """))
      .willReturn(createdJson("""
        {"exchangeId": "%s", "idempotencyKey": "VERIFYING-1", "outcome": "RELEASE", "operator": "ops-alice",
         "decidedAt": "2026-12-01T09:30:00.123456Z"}
        """.formatted(SOME_EXCHANGE_ID))));
    var expected = new ReviewDecisionResponse(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, ReviewOutcome.RELEASE,
      SOME_OPERATOR, Instant.parse("2026-12-01T09:30:00.123456Z"));

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(),
      client -> client.recordReviewDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_REVIEW_DECISION_REQUEST));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldThrowTheApiErrorOfAReusedIdempotencyKey() {
    // given
    SERVER.stubFor(post(urlEqualTo(REVIEW_DECISIONS_PATH)).willReturn(aResponse().withStatus(422)
      .withHeader("Content-Type", "application/json")
      .withBody("""
        {"code": "CSW-CMP-0008", "status": "UNPROCESSABLE_CONTENT", "message": "Key reused",
         "details": {"documentLink": "https://errors.test/CSW-CMP-0008", "errors": {}}}
        """)));
    var expected = new Failure(422, Optional.of(new ApiError("CSW-CMP-0008", "UNPROCESSABLE_CONTENT",
      "Key reused", new ApiError.Detail("https://errors.test/CSW-CMP-0008", Map.<String, List<String>>of()))),
      "compliance-service answered 422 CSW-CMP-0008");

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(), client -> Failure.of(catchThrowableOfType(
      ComplianceServiceException.class,
      () -> client.recordReviewDecision(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_REVIEW_DECISION_REQUEST))));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldLinkAKycDocumentUnderItsIdempotencyKeyWithoutSendingACredential() {
    // given
    SERVER.stubFor(post(urlEqualTo("/internal/v1/compliance-records/" + SOME_EXCHANGE_ID + "/kyc-documents"))
      .withHeader("Authorization", absent())
      .withHeader("Idempotency-Key", equalTo(SOME_IDEMPOTENCY_KEY))
      .withRequestBody(equalToJson("""
        {"documentReference": "%s", "operator": "ops-alice"}
        """.formatted(SOME_DOCUMENT_REFERENCE)))
      .willReturn(createdJson("""
        {"exchangeId": "%s", "idempotencyKey": "VERIFYING-1", "documentReference": "%s", "operator": "ops-alice",
         "linkedAt": "2026-12-01T09:30:00Z"}
        """.formatted(SOME_EXCHANGE_ID, SOME_DOCUMENT_REFERENCE))));
    var expected = new KycDocumentLinkResponse(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_DOCUMENT_REFERENCE,
      SOME_OPERATOR, Instant.parse("2026-12-01T09:30:00Z"));

    // when
    var actual = withClient(contextRunner, SERVER.baseUrl(),
      client -> client.linkKycDocument(SOME_EXCHANGE_ID, SOME_IDEMPOTENCY_KEY, SOME_KYC_DOCUMENT_LINK_REQUEST));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldKeepThePathPrefixOfTheBaseUrl() {
    // given
    SERVER.stubFor(post(urlEqualTo("/compliance" + PATH)).willReturn(okJson(DECISION_BODY)));

    // when
    var actual = screenWith(SERVER.baseUrl() + "/compliance/");

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new ScreeningDecisionResponse(SOME_EXCHANGE_ID, Decision.REFUSE));
  }

  @Test
  void shouldThrowTheApiErrorOfARefusedCall() {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(401)
      .withHeader("Content-Type", "application/json")
      .withBody("""
        {"code": "CSW-CMP-0002", "status": "UNAUTHORIZED", "message": "The caller is not admitted",
         "details": {"documentLink": "https://errors.test/CSW-CMP-0002", "errors": {}}}
        """)));
    var expected = new Failure(401, Optional.of(new ApiError("CSW-CMP-0002", "UNAUTHORIZED",
      "The caller is not admitted", new ApiError.Detail("https://errors.test/CSW-CMP-0002",
        Map.<String, List<String>>of()))),
      "compliance-service answered 401 CSW-CMP-0002");

    // when
    var actual = failureWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  // ADR-0019: the service answers a sanitised 500 when the screening vendor refuses a request built from its
  // configuration; a caller must not retry it.
  @Test
  void shouldThrowTheApiErrorOfAServerError() {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(500)
      .withHeader("Content-Type", "application/json")
      .withBody("""
        {"code": "CSW-CMP-0007", "status": "INTERNAL_SERVER_ERROR", "message": "Internal Server Error",
         "details": {"documentLink": "https://errors.test/CSW-CMP-0007", "errors": {}}}
        """)));
    var expected = new Failure(500, Optional.of(new ApiError("CSW-CMP-0007", "INTERNAL_SERVER_ERROR",
      "Internal Server Error", new ApiError.Detail("https://errors.test/CSW-CMP-0007",
        Map.<String, List<String>>of()))),
      "compliance-service answered 500 CSW-CMP-0007");

    // when
    var actual = failureWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldThrowWithoutAnApiErrorWhenTheBodyIsNotOne() {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH)).willReturn(aResponse().withStatus(502).withBody("Bad gateway")));

    // when
    var actual = failureWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new Failure(502, Optional.empty(), "compliance-service answered 502"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"<html>Proxy</html>", "{\"exchangeId\": \"%s\", \"decision\": \"MAYBE\"}"})
  void shouldThrowWhenASuccessfulAnswerCannotBeRead(String body) {
    // given
    SERVER.stubFor(post(urlEqualTo(PATH)).willReturn(okJson(body.formatted(SOME_EXCHANGE_ID))));

    // when
    var actual = failureWith(SERVER.baseUrl());

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new Failure(200, Optional.empty(), "compliance-service answered 200 with a body that cannot be read"));
  }

  @Test
  void shouldThrowWhenTheServiceCannotBeReached() {
    // given
    var stopped = new WireMockServer(wireMockConfig().dynamicPort());
    stopped.start();
    var unreachableUrl = stopped.baseUrl();
    stopped.stop();

    // when
    var actual = failureWith(unreachableUrl);

    // then
    assertThat(actual).usingRecursiveComparison()
      .isEqualTo(new Failure(0, Optional.empty(), "compliance-service could not be reached"));
  }

  @Test
  void shouldNotReplaceAClientTheServiceDefinesItself() {
    // given
    var own = new ComplianceServiceClient() {

      @Override
      public ScreeningDecisionResponse screenRecipientAddress(RecipientAddressScreeningRequest request) {
        return new ScreeningDecisionResponse(request.exchangeId(), Decision.HOLD);
      }

      @Override
      public ComplianceRecordResponse getComplianceRecord(UUID exchangeId) {
        return new ComplianceRecordResponse(exchangeId, List.of(), List.of(), List.of(), List.of());
      }

      @Override
      public ReviewDecisionResponse recordReviewDecision(UUID exchangeId, String idempotencyKey,
        ReviewDecisionRequest request) {
        return new ReviewDecisionResponse(exchangeId, idempotencyKey, request.outcome(), request.operator(),
          Instant.EPOCH);
      }

      @Override
      public KycDocumentLinkResponse linkKycDocument(UUID exchangeId, String idempotencyKey,
        KycDocumentLinkRequest request) {
        return new KycDocumentLinkResponse(exchangeId, idempotencyKey, request.documentReference(),
          request.operator(), Instant.EPOCH);
      }
    };

    // when
    var actual = withClient(contextRunner.withBean(ComplianceServiceClient.class, () -> own),
      SERVER.baseUrl(), client -> client);

    // then
    assertThat(actual).isSameAs(own);
  }

  @Test
  void shouldGiveNoClientWithoutABaseUrl() {
    // when
    var actual = new AtomicReference<Map<String, ComplianceServiceClient>>();
    contextRunner.run(context -> actual.set(context.getBeansOfType(ComplianceServiceClient.class)));

    // then
    assertThat(actual.get()).isEmpty();
  }

  private ScreeningDecisionResponse screenWith(String baseUrl) {
    return withClient(contextRunner, baseUrl,
      client -> client.screenRecipientAddress(SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST));
  }

  private Failure failureWith(String baseUrl) {
    return withClient(contextRunner, baseUrl, client -> Failure.of(catchThrowableOfType(
      ComplianceServiceException.class,
      () -> client.screenRecipientAddress(SOME_RECIPIENT_ADDRESS_SCREENING_REQUEST))));
  }

  private static <T> T withClient(ApplicationContextRunner runner, String baseUrl,
    Function<ComplianceServiceClient, T> call) {
    var result = new AtomicReference<T>();
    runner.withPropertyValues("application.clients.compliance.url=" + baseUrl)
      .run(context -> result.set(call.apply(context.getBean(ComplianceServiceClient.class))));
    return result.get();
  }

  private static ResponseDefinitionBuilder okJson(String body) {
    return aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body);
  }

  // compliance-service answers the request that records a review entry with 201.
  private static ResponseDefinitionBuilder createdJson(String body) {
    return aResponse().withStatus(201).withHeader("Content-Type", "application/json").withBody(body);
  }
}
