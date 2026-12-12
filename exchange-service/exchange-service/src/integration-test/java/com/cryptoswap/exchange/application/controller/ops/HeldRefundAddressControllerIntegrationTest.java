package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REASON;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.uniqueHoldingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.uniqueHoldingMoveFailedWithHeldAddressExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.uniqueHoldingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeResponseOf;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.uniqueReturnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundAddressMissingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.HeldRefundAddressDecisionRequest;
import com.cryptoswap.exchange.api.model.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class HeldRefundAddressControllerIntegrationTest extends RestControllerAbstractTest {

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;

  @Autowired
  HeldRefundAddressControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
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

  @BeforeEach
  void clearTheHeldAddress() {
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC, SOME_REFUND_ADDRESS,
      Decision.PROCEED);
  }

  @ParameterizedTest
  @EnumSource(value = Decision.class, names = {"HOLD", "REFUSE"})
  void shouldKeepTheAddressHeldWhenScreeningDoesNotClearIt(Decision decision) throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC, SOME_REFUND_ADDRESS,
      decision);

    // when
    var result = decide(held.publicId(), "held-release-screened", HeldRefundAddressOutcome.RELEASE,
      SOME_REFUND_ADDRESS);

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.REFUND_ADDRESS_REFUSED,
      "The Refund Address cannot be used for an Exchange; give another address or contact support");
    assertThat(exchanges.findByPublicId(held.publicId())).get().usingRecursiveComparison().ignoringFields("version")
      .isEqualTo(held);
    assertThat(refundAddressSignals(held)).isZero();
    assertThat(jdbcTemplate.queryForObject("select count(*) from exchange_operator_action", Integer.class)).isZero();
  }

  @Test
  void shouldReleaseTheHeldAddressAndTellTheWorkflow() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = decide(held.publicId(), "held-release", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(held.publicId())).get().usingRecursiveComparison().ignoringFields("version")
      .isEqualTo(held.decideHeldRefundAddress(order("held-release", HeldRefundAddressOutcome.RELEASE,
        SOME_REFUND_ADDRESS)).exchange());
    assertThat(refundAddressSignals(held)).isEqualTo(1);
  }

  @Test
  void shouldReleaseAnAddressHeldAfterAFailedMoveAndTellTheWorkflow() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingMoveFailedWithHeldAddressExchange());

    // when
    var result = decide(held.publicId(), "held-release-failed-move", HeldRefundAddressOutcome.RELEASE,
      SOME_REFUND_ADDRESS);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(held.publicId())).get().usingRecursiveComparison().ignoringFields("version")
      .isEqualTo(held.decideHeldRefundAddress(order("held-release-failed-move", HeldRefundAddressOutcome.RELEASE,
        SOME_REFUND_ADDRESS)).exchange());
    assertThat(refundAddressSignals(held)).isEqualTo(1);
  }

  @Test
  void shouldAnswerTheReleasedAddressAsTheRefundAddress() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = decide(held.publicId(), "held-release-answer", HeldRefundAddressOutcome.RELEASE,
      SOME_REFUND_ADDRESS);

    // then
    assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
      .isEqualTo(exchangeResponseOf(exchanges.findByPublicId(held.publicId()).orElseThrow()));
  }

  @Test
  void shouldRecordTheReleaseUnderTheExchange() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    decide(held.publicId(), "held-release-action", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);

    // then
    assertThat(actionsOn(held)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RELEASE_HELD_REFUND_ADDRESS,
        SubjectType.EXCHANGE, held.publicId().toString(), SOME_HELD_ADDRESS_REASON, Instant.EPOCH));
  }

  @Test
  void shouldRefuseTheHeldAddressAndTellTheWorkflowNothing() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = decide(held.publicId(), "held-refuse", HeldRefundAddressOutcome.REFUSE, SOME_REFUND_ADDRESS);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(held.publicId())).get().usingRecursiveComparison().ignoringFields("version")
      .isEqualTo(held.decideHeldRefundAddress(order("held-refuse", HeldRefundAddressOutcome.REFUSE,
        SOME_REFUND_ADDRESS)).exchange());
    assertThat(refundAddressSignals(held)).isZero();
    assertThat(actionsOn(held)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.REFUSE_HELD_REFUND_ADDRESS);
  }

  @Test
  void shouldAskTheGuestForAnAddressAgainOnceTheHeldOneIsRefused() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());
    decide(held.publicId(), "held-refuse-guest", HeldRefundAddressOutcome.REFUSE, SOME_REFUND_ADDRESS);

    // when
    var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, held.publicId())).andReturn();

    // then
    assertThat(responseReader.read(result, ExchangeResponse.class).refund()).extracting("state")
      .isEqualTo(RefundState.NO_REFUND_ADDRESS);
  }

  @Test
  void shouldShowTheHeldAddressInTheExchangeView() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = mockMvc.perform(get(OpsRoutes.EXCHANGE, held.publicId())
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))).andReturn();

    // then
    assertThat(responseReader.read(result, OpsExchangeResponse.class))
      .extracting(OpsExchangeResponse::heldRefundAddress, OpsExchangeResponse::refundAddress)
      .containsExactly(SOME_REFUND_ADDRESS, null);
  }

  @Test
  void shouldAnswerAReplayWithoutRecordingItAgain() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());
    var first = decide(held.publicId(), "held-replay", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);

    // when
    var second = decide(held.publicId(), "held-replay", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);

    // then
    assertThat(responseReader.read(second, OpsExchangeResponse.class))
      .isEqualTo(responseReader.read(first, OpsExchangeResponse.class));
    assertThat(actionsOn(held)).hasSize(1);
    assertThat(refundAddressSignals(held)).isEqualTo(1);
  }

  @Test
  void shouldAnswerARefusalRetriedWithoutRecordingItAgain() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());
    var first = decide(held.publicId(), "held-refuse-replay", HeldRefundAddressOutcome.REFUSE, SOME_REFUND_ADDRESS);

    // when
    var second = decide(held.publicId(), "held-refuse-replay", HeldRefundAddressOutcome.REFUSE, SOME_REFUND_ADDRESS);

    // then
    assertThat(responseReader.read(second, OpsExchangeResponse.class))
      .isEqualTo(responseReader.read(first, OpsExchangeResponse.class));
    assertThat(actionsOn(held)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.REFUSE_HELD_REFUND_ADDRESS);
  }

  @Test
  void shouldRefuseAKeyReusedForAnotherDecision() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());
    decide(held.publicId(), "held-reused", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);
    var released = exchanges.findByPublicId(held.publicId()).orElseThrow();

    // when
    var result = decide(held.publicId(), "held-reused", HeldRefundAddressOutcome.REFUSE, SOME_REFUND_ADDRESS);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "The Idempotency-Key held-reused was already used for a different decision on a held Refund Address");
    assertThat(exchanges.findByPublicId(held.publicId())).get().usingRecursiveComparison().isEqualTo(released);
  }

  @Test
  void shouldRefuseADecisionOnAnotherAddressThanTheOneHeld() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = decide(held.publicId(), "held-other", HeldRefundAddressOutcome.RELEASE, OTHER_REFUND_ADDRESS);

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.HELD_REFUND_ADDRESS_NOT_OPEN,
      "Exchange %s holds no such Refund Address for an operator's decision".formatted(held.publicId()));
    assertUnchanged(held);
  }

  @ParameterizedTest
  @MethodSource("exchangesHoldingNoLateAddress")
  void shouldRefuseADecisionWithNoLateAddressHeld(Supplier<Exchange> exchange) throws Exception {
    // given
    var saved = exchanges.save(exchange.get());

    // when
    var result = decide(saved.publicId(), "held-none", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.HELD_REFUND_ADDRESS_NOT_OPEN,
      "Exchange %s holds no such Refund Address for an operator's decision".formatted(saved.publicId()));
    assertUnchanged(saved);
  }

  static Stream<Supplier<Exchange>> exchangesHoldingNoLateAddress() {
    return Stream.of(() -> uniqueRefundAddressMissingExchange(), () -> uniqueHoldingPostedExchange(),
      () -> uniqueReturnAddressMissingExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY)
        .exchange());
  }

  @Test
  void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
    // given
    var unknown = UUID.randomUUID();

    // when
    var result = decide(unknown, "held-unknown", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);

    // then
    assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
      "No Exchange has the Exchange ID %s".formatted(unknown));
  }

  @Test
  void shouldRefuseADecisionWithoutAnOutcomeAddressOrReason() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = post(held.publicId(), "held-invalid", "{\"refundAddress\":\" \",\"reason\":\" \"}");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of("outcome", List.of("must not be null"), "refundAddress",
        List.of("must have no whitespace", "must not be blank"), "reason", List.of("must not be blank")));
    assertUnchanged(held);
  }

  @Test
  void shouldRefuseAReasonThatIsNotWellFormedUnicode() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = post(held.publicId(), "held-surrogate", "{\"outcome\":\"RELEASE\",\"refundAddress\":\""
      + SOME_REFUND_ADDRESS + "\",\"reason\":\"ops-\\ud800\"}");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of("reason", List.of("must be well-formed Unicode")));
    assertUnchanged(held);
  }

  @Test
  void shouldRefuseADecisionWithoutAnIdempotencyKey() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = post(held.publicId(), null, body(HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS));

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
      "Required header 'Idempotency-Key' is not present.");
    assertUnchanged(held);
  }

  @Test
  void shouldRefuseTheRequestWithoutAnOperatorKey() throws Exception {
    // given
    var held = exchanges.save(uniqueHoldingHeldExchange());

    // when
    var result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
      .post(OpsRoutes.EXCHANGE_HELD_REFUND_ADDRESS, held.publicId())
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "held-no-operator").contentType(MediaType.APPLICATION_JSON)
      .content(body(HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS))).andReturn();

    // then
    assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
    assertUnchanged(held);
  }

  @Test
  void shouldKeepTheAddressHeldWhenTheActionCannotBeRecorded() throws Exception {
    // given
    var refusedReason = "The audit trail refuses this reason";
    jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_held_reason "
      + "check (reason <> '" + refusedReason + "')");
    try {
      var held = exchanges.save(uniqueHoldingHeldExchange());

      // when
      var result = post(held.publicId(), "held-unrecorded", objectMapper.writeValueAsString(
        new HeldRefundAddressDecisionRequest(HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS, refusedReason)));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertUnchanged(held);
    } finally {
      jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_held_reason");
    }
  }

  private static HeldRefundAddressOrder order(String key, HeldRefundAddressOutcome outcome, String address) {
    return new HeldRefundAddressOrder(key,
      com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome.valueOf(outcome.name()), address,
      SOME_HELD_ADDRESS_REASON);
  }

  private MvcResult decide(UUID exchangeId, String key, HeldRefundAddressOutcome outcome, String address)
    throws Exception {
    return post(exchangeId, key, body(outcome, address));
  }

  private String body(HeldRefundAddressOutcome outcome, String address) {
    return objectMapper.writeValueAsString(new HeldRefundAddressDecisionRequest(outcome, address,
      SOME_HELD_ADDRESS_REASON));
  }

  private MvcResult post(UUID exchangeId, @Nullable String key, String body) throws Exception {
    var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
      .post(OpsRoutes.EXCHANGE_HELD_REFUND_ADDRESS, exchangeId)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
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
    assertThat(refundAddressSignals(exchange)).isZero();
  }

  private int refundAddressSignals(Exchange exchange) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ? and record_type like ?", Integer.class,
      exchange.publicId().toString(), "%RefundAddressSignalEntry"));
  }
}
