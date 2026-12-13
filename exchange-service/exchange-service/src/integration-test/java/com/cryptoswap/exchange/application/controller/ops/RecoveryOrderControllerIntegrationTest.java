package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeResponseOf;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.uniquePartConvertedAtTheCapExchange;
import static com.cryptoswap.exchange.test.fixtures.PartConvertedReturnFixtures.uniquePartConvertedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.uniquePayoutRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.uniquePayoutTimedOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_REASON;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.refundOrder;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.retryOrder;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.returnOrder;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.uniqueOrderFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.uniquePostingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.uniqueSweepPostingRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.uniqueSweepRefusedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.uniqueRefundScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.uniqueSweepingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RecoveryAction;
import com.cryptoswap.exchange.api.model.RecoveryOrderRequest;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class RecoveryOrderControllerIntegrationTest extends RestControllerAbstractTest {

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;

  @Autowired
  RecoveryOrderControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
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

  @Test
  void shouldRecordARetryAndTheActionAndSignalTheWorkflow() throws Exception {
    // given
    var refused = exchanges.save(uniqueSweepPostingRefusedExchange());

    // when
    var result = order(refused.publicId(), "recovery-retry", RecoveryAction.RETRY);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    var stored = exchanges.findByPublicId(refused.publicId()).orElseThrow();
    assertThat(stored).usingRecursiveComparison().ignoringFields("version", "recoveries.orderedAt")
      .isEqualTo(refused.orderRecovery(retryOrder("recovery-retry"), Clock.systemUTC()).exchange());
    assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
      .isEqualTo(exchangeResponseOf(stored));
    assertThat(actionsOn(refused)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETRY_STEP, SubjectType.EXCHANGE,
        refused.publicId().toString(), SOME_RECOVERY_REASON, Instant.EPOCH));
    assertThat(recoverySignals(refused)).isEqualTo(1);
  }

  @Test
  void shouldRecordARetryOfAStoppedRefundScreening() throws Exception {
    // given
    var stopped = exchanges.save(uniqueRefundScreeningStoppedExchange());

    // when
    var result = order(stopped.publicId(), "recovery-refund-screening", RecoveryAction.RETRY);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(stopped.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version", "recoveries.orderedAt")
      .isEqualTo(stopped.orderRecovery(retryOrder("recovery-refund-screening"), Clock.systemUTC()).exchange());
    assertThat(recoverySignals(stopped)).isEqualTo(1);
  }

  @Test
  void shouldRecordAReturnFromTheVenueAsItsOwnAction() throws Exception {
    // given
    var failed = exchanges.save(uniqueOrderFailedExchange());

    // when
    var result = order(failed.publicId(), "recovery-return", RecoveryAction.RETURN);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(failed.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version", "recoveries.orderedAt")
      .isEqualTo(failed.orderRecovery(returnOrder("recovery-return"), Clock.systemUTC()).exchange());
    assertThat(actionsOn(failed)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETURN_FROM_VENUE);
  }

  @Test
  void shouldRecordAReturnOfAConvertedDepositAfterARefusedPayout() throws Exception {
    // given
    var refused = exchanges.save(uniquePayoutRefusedExchange());

    // when
    var result = order(refused.publicId(), "recovery-converted-return", RecoveryAction.RETURN);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(refused.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version", "recoveries.orderedAt")
      .isEqualTo(refused.orderRecovery(returnOrder("recovery-converted-return"), Clock.systemUTC()).exchange());
    assertThat(actionsOn(refused)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETURN_FROM_VENUE);
    assertThat(recoverySignals(refused)).isEqualTo(1);
  }

  @Test
  void shouldRecordAReturnOfAPartConvertedDeposit() throws Exception {
    // given
    var partConverted = exchanges.save(uniquePartConvertedExchange());

    // when
    var result = order(partConverted.publicId(), "recovery-part-converted-return", RecoveryAction.RETURN);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(partConverted.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version", "recoveries.orderedAt")
      .isEqualTo(partConverted.orderRecovery(returnOrder("recovery-part-converted-return"), Clock.systemUTC())
        .exchange());
    assertThat(actionsOn(partConverted)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETURN_FROM_VENUE);
    assertThat(recoverySignals(partConverted)).isEqualTo(1);
  }

  @Test
  void shouldRecordAReturnOfADepositPartConvertedBeforeTheCap() throws Exception {
    // given
    var capped = exchanges.save(uniquePartConvertedAtTheCapExchange());

    // when
    var result = order(capped.publicId(), "recovery-capped-return", RecoveryAction.RETURN);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(capped.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version", "recoveries.orderedAt")
      .isEqualTo(capped.orderRecovery(returnOrder("recovery-capped-return"), Clock.systemUTC()).exchange());
  }

  @Test
  void shouldRefuseAReturnOfAConvertedDepositWhosePayoutTimedOut() throws Exception {
    // given
    var timedOut = exchanges.save(uniquePayoutTimedOutExchange());

    // when
    var result = order(timedOut.publicId(), "recovery-converted-return-timed-out", RecoveryAction.RETURN);

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.RECOVERY_NOT_OFFERED,
      "Exchange %s is offered no RETURN in PAYOUT_FAILED".formatted(timedOut.publicId()));
    assertUnchanged(timedOut);
  }

  @Test
  void shouldRecordARefundFromCustodyAsItsOwnActionAfterAFailedSweep() throws Exception {
    // given
    var failed = exchanges.save(uniqueSweepRefusedExchange());

    // when
    var result = order(failed.publicId(), "recovery-refund", RecoveryAction.REFUND);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(exchanges.findByPublicId(failed.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version", "recoveries.orderedAt")
      .isEqualTo(failed.orderRecovery(refundOrder("recovery-refund"), Clock.systemUTC()).exchange());
    assertThat(actionsOn(failed)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.REFUND_FROM_CUSTODY);
    assertThat(recoverySignals(failed)).isEqualTo(1);
  }

  @Test
  void shouldRefuseARefundFromCustodyBeforeTheDepositIsPosted() throws Exception {
    // given
    var refused = exchanges.save(uniquePostingRefusedExchange());

    // when
    var result = order(refused.publicId(), "recovery-refund-early", RecoveryAction.REFUND);

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.RECOVERY_NOT_OFFERED,
      "Exchange %s is offered no REFUND in DEPOSIT_POSTING_FAILED".formatted(refused.publicId()));
    assertUnchanged(refused);
  }

  @Test
  void shouldRecordARetryOfARefusedDepositPosting() throws Exception {
    // given
    var refused = exchanges.save(uniquePostingRefusedExchange());

    // when
    var result = order(refused.publicId(), "recovery-retry-deposit", RecoveryAction.RETRY);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(actionsOn(refused)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETRY_STEP);
  }

  @Test
  void shouldAnswerAReplayWithoutRecordingItAgain() throws Exception {
    // given
    var refused = exchanges.save(uniqueSweepPostingRefusedExchange());
    var first = order(refused.publicId(), "recovery-replay", RecoveryAction.RETRY);

    // when
    var second = order(refused.publicId(), "recovery-replay", RecoveryAction.RETRY);

    // then
    assertThat(List.of(first.getResponse().getStatus(), second.getResponse().getStatus()))
      .containsExactly(HttpStatus.OK.value(), HttpStatus.OK.value());
    assertThat(responseReader.read(second, OpsExchangeResponse.class))
      .isEqualTo(responseReader.read(first, OpsExchangeResponse.class));
    assertThat(actionsOn(refused)).hasSize(1);
    assertThat(recoverySignals(refused)).isEqualTo(1);
  }

  @Test
  void shouldRefuseTheOtherActionUnderTheSameKey() throws Exception {
    // given
    var failed = exchanges.save(uniqueOrderFailedExchange());
    order(failed.publicId(), "recovery-reused", RecoveryAction.RETRY);
    var ordered = exchanges.findByPublicId(failed.publicId()).orElseThrow();

    // when
    var result = order(failed.publicId(), "recovery-reused", RecoveryAction.RETURN);

    // then
    assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
      "The Idempotency-Key recovery-reused was already used for a different recovery order");
    assertThat(exchanges.findByPublicId(failed.publicId())).get().usingRecursiveComparison()
      .ignoringFields("version").isEqualTo(ordered);
  }

  @Test
  void shouldRefuseAnActionTheStageDoesNotOffer() throws Exception {
    // given
    var refused = exchanges.save(uniqueSweepPostingRefusedExchange());

    // when
    var result = order(refused.publicId(), "recovery-not-offered", RecoveryAction.RETURN);

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.RECOVERY_NOT_OFFERED,
      "Exchange %s is offered no RETURN in SWEEP_POSTING_FAILED".formatted(refused.publicId()));
    assertUnchanged(refused);
  }

  @Test
  void shouldRefuseARecoveryForAnExchangeThatIsNotStopped() throws Exception {
    // given
    var sweeping = exchanges.save(uniqueSweepingExchange());

    // when
    var result = order(sweeping.publicId(), "recovery-running", RecoveryAction.RETRY);

    // then
    assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.RECOVERY_NOT_OFFERED,
      "Exchange %s is offered no RETRY in SWEEP_TRIGGERED".formatted(sweeping.publicId()));
    assertUnchanged(sweeping);
  }

  @Test
  void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
    // given
    var unknown = UUID.randomUUID();

    // when
    var result = order(unknown, "recovery-unknown", RecoveryAction.RETRY);

    // then
    assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
      "No Exchange has the Exchange ID %s".formatted(unknown));
  }

  @Test
  void shouldRefuseAnOrderWithoutAnActionOrReason() throws Exception {
    // given
    var refused = exchanges.save(uniqueSweepPostingRefusedExchange());

    // when
    var result = post(refused.publicId(), "recovery-invalid", "{\"reason\":\" \"}");

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of("action", List.of("must not be null"), "reason", List.of("must not be blank")));
    assertUnchanged(refused);
  }

  @Test
  void shouldRefuseTheRequestWithoutAnOperatorKey() throws Exception {
    // given
    var refused = exchanges.save(uniqueSweepPostingRefusedExchange());

    // when
    var result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
      .post(OpsRoutes.EXCHANGE_RECOVERY, refused.publicId())
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "recovery-no-operator").contentType(MediaType.APPLICATION_JSON)
      .content(body(RecoveryAction.RETRY))).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    assertUnchanged(refused);
  }

  @Test
  void shouldLeaveTheExchangeStoppedWhenTheActionCannotBeRecorded() throws Exception {
    // given
    var refusedReason = "The audit trail refuses this reason";
    jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_recovery_reason "
      + "check (reason <> '" + refusedReason + "')");
    try {
      var refused = exchanges.save(uniqueSweepPostingRefusedExchange());

      // when
      var result = post(refused.publicId(), "recovery-unrecorded",
        objectMapper.writeValueAsString(new RecoveryOrderRequest(RecoveryAction.RETRY, refusedReason)));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertUnchanged(refused);
    } finally {
      jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_recovery_reason");
    }
  }

  private MvcResult order(UUID exchangeId, String key, RecoveryAction action) throws Exception {
    return post(exchangeId, key, body(action));
  }

  private String body(RecoveryAction action) {
    return objectMapper.writeValueAsString(new RecoveryOrderRequest(action, SOME_RECOVERY_REASON));
  }

  private MvcResult post(UUID exchangeId, @Nullable String key, String body) throws Exception {
    var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
      .post(OpsRoutes.EXCHANGE_RECOVERY, exchangeId)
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
    assertThat(recoverySignals(exchange)).isZero();
  }

  private int recoverySignals(Exchange exchange) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ? and record_type like ?", Integer.class,
      exchange.publicId().toString(), "%RecoverySignalEntry"));
  }
}
