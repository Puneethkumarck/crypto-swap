package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.ComplianceServiceFixtures.complianceApiError;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeResponseOf;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.uniqueHeldExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.ReviewDecisionRequest;
import com.cryptoswap.exchange.api.model.ReviewOutcome;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOrder;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class ReviewDecisionControllerIntegrationTest extends RestControllerAbstractTest {

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;

  @Autowired
  ReviewDecisionControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
    ExchangeRepository exchanges) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.exchanges = exchanges;
  }

  @BeforeEach
  @AfterEach
  void clearActions() {
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @ParameterizedTest
  @EnumSource(ReviewOutcome.class)
  void shouldRecordTheDecisionThenMoveTheExchangeAndSignalTheWorkflow(ReviewOutcome outcome) throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    recorded(held, "review-" + outcome, outcome);

    // when
    var result = decide(held.publicId(), "review-" + outcome, outcome);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    var stored = exchanges.findByPublicId(held.publicId()).orElseThrow();
    assertThat(stored.getCurrentState()).isEqualTo(outcome == ReviewOutcome.RELEASE
      ? Exchange.Stage.DEPOSIT_RELEASED
      : Exchange.Stage.DEPOSIT_REFUSED);
    assertThat(stored).usingRecursiveComparison().ignoringFields("version", "review.decidedAt", "stageHistory")
      .isEqualTo(held.decideReview(order("review-" + outcome, outcome), Clock.systemUTC()).exchange());
    assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
      .isEqualTo(exchangeResponseOf(stored));
    assertThat(actionsOn(held)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, outcome == ReviewOutcome.RELEASE
        ? OperatorActionType.RELEASE_FROM_REVIEW
        : OperatorActionType.REFUND_FROM_REVIEW, SubjectType.EXCHANGE,
        held.publicId().toString(), SOME_REVIEW_REASON, Instant.EPOCH));
    assertThat(reviewSignals(held)).isEqualTo(1);
    assertThat(complianceService.review().reviewCalls(held.publicId())).isEqualTo(1);
  }

  @Test
  void shouldAnswerAReplayWithoutCallingComplianceServiceAgain() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    recorded(held, "review-replay", ReviewOutcome.RELEASE);
    var first = decide(held.publicId(), "review-replay", ReviewOutcome.RELEASE);

    // when
    var second = decide(held.publicId(), "review-replay", ReviewOutcome.RELEASE);

    // then
    assertThat(List.of(first.getResponse().getStatus(), second.getResponse().getStatus()))
      .containsExactly(HttpStatus.OK.value(), HttpStatus.OK.value());
    assertThat(responseReader.read(second, OpsExchangeResponse.class))
      .isEqualTo(responseReader.read(first, OpsExchangeResponse.class));
    assertThat(complianceService.review().reviewCalls(held.publicId())).isEqualTo(1);
    assertThat(actionsOn(held)).hasSize(1);
    assertThat(reviewSignals(held)).isEqualTo(1);
  }

  @Test
  void shouldRefuseTheOtherDecisionUnderTheSameKey() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    recorded(held, "review-reused", ReviewOutcome.RELEASE);
    decide(held.publicId(), "review-reused", ReviewOutcome.RELEASE);

    // when
    var result = decide(held.publicId(), "review-reused", ReviewOutcome.REFUND);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "The Idempotency-Key review-reused was already used for the other review decision");
    assertThat(exchanges.findByPublicId(held.publicId()).orElseThrow().getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_RELEASED);
  }

  @Test
  void shouldRefuseAnExchangeNotHeldWithoutCallingComplianceService() throws Exception {
    // given
    var created = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));

    // when
    var result = decide(created.publicId(), "review-not-held", ReviewOutcome.RELEASE);

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.REVIEW_NOT_OPEN,
      "Exchange %s is not held for a review".formatted(created.publicId()));
    assertThat(complianceService.review().reviewCalls(created.publicId())).isZero();
    assertUnchanged(created);
  }

  @Test
  void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
    // given
    var unknown = UUID.randomUUID();

    // when
    var result = decide(unknown, "review-unknown", ReviewOutcome.RELEASE);

    // then
    assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
      "No Exchange has the Exchange ID %s".formatted(unknown));
  }

  @Test
  void shouldAnswerUnavailableAndLeaveTheExchangeHeldWhenComplianceServiceFails() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    complianceService.review().refusesReview(held.publicId(), 503,
      complianceApiError("CSW-CMP-0503", "Service Unavailable"));

    // when
    var result = decide(held.publicId(), "review-down", ReviewOutcome.RELEASE);

    // then
    assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
    assertUnchanged(held);
  }

  @Test
  void shouldRefuseAKeyComplianceServiceHoldsForAnotherDecision() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());
    complianceService.review().refusesReview(held.publicId(), 422,
      complianceApiError("CSW-CMP-0008", "Unprocessable Entity"));

    // when
    var result = decide(held.publicId(), "review-held-there", ReviewOutcome.REFUND);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "The Idempotency-Key review-held-there was already used in compliance-service for a different request");
    assertUnchanged(held);
  }

  @Test
  void shouldRefuseADecisionWithoutAnOutcomeOrReason() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());

    // when
    var result = post(held.publicId(), ALICE_KEY, "review-invalid", "{\"reason\":\" \"}");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of("outcome", List.of("must not be null"), "reason", List.of("must not be blank")));
    assertUnchanged(held);
  }

  @ParameterizedTest
  @CsvSource({"ab", "'review key'"})
  void shouldRefuseAKeyThatIsNotThreeToThirtySixVisibleCharacters(String key) throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());

    // when
    var result = post(held.publicId(), ALICE_KEY, key, body(ReviewOutcome.RELEASE));

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "The Idempotency-Key header must be 3 to 36 visible ASCII characters");
    assertUnchanged(held);
  }

  @Test
  void shouldRefuseARequestWithoutAKey() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());

    // when
    var result = post(held.publicId(), ALICE_KEY, null, body(ReviewOutcome.RELEASE));

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "Required header 'Idempotency-Key' is not present.");
    assertUnchanged(held);
  }

  @Test
  void shouldRefuseTheRequestWithoutAnOperatorKey() throws Exception {
    // given
    var held = exchanges.save(uniqueHeldExchange());

    // when
    var result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
      .post(OpsRoutes.EXCHANGE_REVIEW_DECISION, held.publicId())
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "review-no-operator").contentType(MediaType.APPLICATION_JSON)
      .content(body(ReviewOutcome.RELEASE))).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    assertUnchanged(held);
  }

  @Test
  void shouldLeaveTheExchangeHeldWhenTheActionCannotBeRecorded() throws Exception {
    // given
    var refused = "The audit trail refuses this reason";
    jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_review_reason "
      + "check (reason <> '" + refused + "')");
    try {
      var held = exchanges.save(uniqueHeldExchange());
      complianceService.review().recordsReview(held.publicId(), "review-unrecorded",
        new com.cryptoswap.compliance.api.model.ReviewDecisionRequest(
          com.cryptoswap.compliance.api.model.ReviewOutcome.RELEASE, ALICE));

      // when
      var result = post(held.publicId(), ALICE_KEY, "review-unrecorded",
        objectMapper.writeValueAsString(new ReviewDecisionRequest(ReviewOutcome.RELEASE, refused)));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertUnchanged(held);
    } finally {
      jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_review_reason");
    }
  }

  private static ReviewOrder order(String key, ReviewOutcome outcome) {
    return new ReviewOrder(key, com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome.valueOf(
      outcome.name()), SOME_REVIEW_REASON);
  }

  private void recorded(Exchange exchange, String key, ReviewOutcome outcome) {
    complianceService.review().recordsReview(exchange.publicId(), key,
      new com.cryptoswap.compliance.api.model.ReviewDecisionRequest(
        com.cryptoswap.compliance.api.model.ReviewOutcome.valueOf(outcome.name()), ALICE));
  }

  private MvcResult decide(UUID exchangeId, String key, ReviewOutcome outcome) throws Exception {
    return post(exchangeId, ALICE_KEY, key, body(outcome));
  }

  private String body(ReviewOutcome outcome) {
    return objectMapper.writeValueAsString(new ReviewDecisionRequest(outcome, SOME_REVIEW_REASON));
  }

  private MvcResult post(UUID exchangeId, String operatorKey, @Nullable String key, String body) throws Exception {
    var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
      .post(OpsRoutes.EXCHANGE_REVIEW_DECISION, exchangeId)
      .header(HttpHeaders.AUTHORIZATION, bearer(operatorKey))
      .contentType(MediaType.APPLICATION_JSON).content(body);
    if (key != null) {
      request.header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key);
    }
    return mockMvc.perform(request).andReturn();
  }

  private List<OperatorActionResponse> actionsOn(Exchange exchange) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .param("subjectType", SubjectType.EXCHANGE.name())
      .param("subject", exchange.publicId().toString())).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ActionPage.class).content();
  }

  private void assertUnchanged(Exchange exchange) throws Exception {
    assertThat(exchanges.findByPublicId(exchange.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version").isEqualTo(exchange);
    assertThat(actionsOn(exchange)).isEmpty();
    assertThat(reviewSignals(exchange)).isZero();
  }

  private int reviewSignals(Exchange exchange) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ? and record_type like ?", Integer.class,
      exchange.publicId().toString(), "%ReviewSignalEntry"));
  }
}
