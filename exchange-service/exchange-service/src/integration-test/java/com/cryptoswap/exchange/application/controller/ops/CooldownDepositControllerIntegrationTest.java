package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueCooledExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withHeldCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreenedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.extraDepositResponseOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewOutcome;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.CooldownDepositReportRequest;
import com.cryptoswap.exchange.api.model.CooldownDepositRescreenRequest;
import com.cryptoswap.exchange.api.model.CooldownDepositReviewRequest;
import com.cryptoswap.exchange.api.model.CooldownReviewOutcome;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

class CooldownDepositControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String REASON = "Checked by compliance";

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;

  @Autowired
  CooldownDepositControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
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
  void shouldRecordARefundInComplianceServiceAuditItAndSignalTheWorkflow() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));
    complianceService.stubComplianceRecord(held.publicId(), recordOf(held, ScreeningResult.FLAGGED));
    complianceService.review().recordsReview(held.publicId(), "cooldown-refund-1",
      new ReviewDecisionRequest(ReviewOutcome.REFUND, ALICE, cooldownScreeningReference(held)));

    // when
    var result = decide(held, "cooldown-refund-1", "REFUND");

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    var stored = recordOf(held);
    assertThat(stored.getCurrentState()).isEqualTo(ExtraDeposit.Status.REFUND_DECIDED);
    assertThat(responseReader.read(result, OpsExtraDepositResponse.class)).isEqualTo(extraDepositResponseOf(stored));
    assertThat(responseReader.read(result, OpsExtraDepositResponse.class).underReview()).isTrue();
    assertThat(actionsOn(held)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.REFUND_COOLDOWN_DEPOSIT,
        SubjectType.EXCHANGE, held.publicId().toString(),
        "extra deposit %s: %s".formatted(stored.publicId(), REASON), Instant.EPOCH));
    assertThat(signals(held)).isEqualTo(1);
    assertThat(complianceService.review().reviewCalls(held.publicId())).isEqualTo(1);
  }

  @Test
  void shouldKeepAHeldDepositAndShowTheReportDue() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.REFUSE));
    complianceService.review().recordsReview(held.publicId(), "cooldown-keep-1",
      new ReviewDecisionRequest(ReviewOutcome.KEEP, ALICE, cooldownScreeningReference(held)));

    // when
    var result = decide(held, "cooldown-keep-1", "KEEP");

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    var answer = responseReader.read(result, OpsExtraDepositResponse.class);
    assertThat(answer.reportDue()).isTrue();
    assertThat(answer.reportMadeAt()).isNull();
    assertThat(recordOf(held).getCurrentState()).isEqualTo(ExtraDeposit.Status.KEPT);
    assertThat(actionsOn(held)).singleElement().extracting(OperatorActionResponse::action)
      .isEqualTo(OperatorActionType.KEEP_COOLDOWN_DEPOSIT);
  }

  @Test
  void shouldAnswerTheSameDecisionAgainWithoutRecordingIt() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));
    complianceService.review().recordsReview(held.publicId(), "cooldown-keep-replay",
      new ReviewDecisionRequest(ReviewOutcome.KEEP, ALICE, cooldownScreeningReference(held)));
    var first = decide(held, "cooldown-keep-replay", "KEEP");

    // when
    var second = decide(held, "cooldown-keep-replay", "KEEP");

    // then
    assertThat(List.of(first.getResponse().getStatus(), second.getResponse().getStatus()))
      .containsExactly(HttpStatus.OK.value(), HttpStatus.OK.value());
    assertThat(actionsOn(held)).hasSize(1);
    assertThat(signals(held)).isEqualTo(1);
    assertThat(complianceService.review().reviewCalls(held.publicId())).isEqualTo(1);
  }

  @Test
  void shouldRefuseTheSameKeyForAnotherOutcome() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));
    complianceService.review().recordsReview(held.publicId(), "cooldown-reused",
      new ReviewDecisionRequest(ReviewOutcome.KEEP, ALICE, cooldownScreeningReference(held)));
    decide(held, "cooldown-reused", "KEEP");

    // when
    var result = decide(held, "cooldown-reused", "REFUND");

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.UNPROCESSABLE_CONTENT.value(),
      ErrorCodes.IDEMPOTENCY_KEY_REUSED));
    assertThat(actionsOn(held)).hasSize(1);
  }

  @Test
  void shouldRefuseADecisionOnADepositNotHeld() throws Exception {
    // given
    var screened = exchanges.save(withScreenedCooldownDeposit(uniqueCooledExchange()));

    // when
    var result = decide(screened, "cooldown-not-held", "KEEP");

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.COOLDOWN_REVIEW_NOT_OPEN));
    assertThat(complianceService.review().reviewCalls(screened.publicId())).isZero();
    assertThat(actionsOn(screened)).isEmpty();
    assertThat(signals(screened)).isZero();
  }

  @Test
  void shouldAnswerNotFoundForATransferWithNoCooldownDeposit() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));

    // when
    var result = postTo(OpsRoutes.COOLDOWN_DEPOSIT_REVIEW_DECISION, held, "another-transfer", "cooldown-unknown",
      objectMapper.writeValueAsString(new CooldownDepositReviewRequest(CooldownReviewOutcome.KEEP, REASON)));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.NOT_FOUND.value(), ErrorCodes.EXTRA_DEPOSIT_NOT_FOUND));
  }

  @Test
  void shouldRefuseARelease() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));

    // when
    var result = decide(held, "cooldown-release", "RELEASE");

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.BAD_REQUEST.value(), ErrorCodes.INVALID_REQUEST));
    assertThat(complianceService.review().reviewCalls(held.publicId())).isZero();
  }

  @Test
  void shouldRefuseTheRequestWithoutAnOperatorKey() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));

    // when
    var result = mockMvc.perform(post(OpsRoutes.COOLDOWN_DEPOSIT_REVIEW_DECISION, held.publicId(), EXTRA_TRANSFER_ID)
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "cooldown-no-operator").contentType(MediaType.APPLICATION_JSON)
      .content(body("KEEP"))).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    assertThat(complianceService.review().reviewCalls(held.publicId())).isZero();
  }

  @Test
  void shouldChangeNothingWhenComplianceServiceIsUnavailable() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));
    complianceService.review().refusesReview(held.publicId(), HttpStatus.SERVICE_UNAVAILABLE.value(),
      Map.of("code", "CSW-CMP-0002", "message", "down"));

    // when
    var result = decide(held, "cooldown-unavailable", "KEEP");

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.SERVICE_UNAVAILABLE.value(),
      ErrorCodes.SERVICE_UNAVAILABLE));
    assertThat(recordOf(held).getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_HELD);
    assertThat(actionsOn(held)).isEmpty();
    assertThat(signals(held)).isZero();
  }

  @Test
  void shouldScreenAgainAHoldTheVendorCouldNotAnswer() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));
    complianceService.stubComplianceRecord(held.publicId(), recordOf(held, ScreeningResult.UNAVAILABLE));

    // when
    var result = postTo(OpsRoutes.RESCREEN_COOLDOWN_DEPOSIT, held, EXTRA_TRANSFER_ID, "cooldown-rescreen",
      objectMapper.writeValueAsString(new CooldownDepositRescreenRequest(REASON)));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    var stored = recordOf(held);
    assertThat(stored.getCurrentState()).isEqualTo(ExtraDeposit.Status.SCREENING_TRIGGERED);
    assertThat(stored.awaitedReference()).hasValueSatisfying(reference -> assertThat(reference).endsWith(
      ":SCREENING:2"));
    assertThat(actionsOn(held)).singleElement().extracting(OperatorActionResponse::action)
      .isEqualTo(OperatorActionType.RESCREEN_COOLDOWN_DEPOSIT);
    assertThat(complianceService.review().reviewCalls(held.publicId())).isZero();
  }

  @Test
  void shouldRefuseARescreenOfAHoldTheVendorAnswered() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));
    complianceService.stubComplianceRecord(held.publicId(), recordOf(held, ScreeningResult.FLAGGED));

    // when
    var result = postTo(OpsRoutes.RESCREEN_COOLDOWN_DEPOSIT, held, EXTRA_TRANSFER_ID, "cooldown-rescreen-no",
      objectMapper.writeValueAsString(new CooldownDepositRescreenRequest(REASON)));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.RESCREEN_NOT_OFFERED));
    assertThat(actionsOn(held)).isEmpty();
    assertThat(signals(held)).isZero();
  }

  @Test
  void shouldRecordWhenTheReportOnAKeptDepositWasMade() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));
    complianceService.review().recordsReview(held.publicId(), "cooldown-keep-report",
      new ReviewDecisionRequest(ReviewOutcome.KEEP, ALICE, cooldownScreeningReference(held)));
    decide(held, "cooldown-keep-report", "KEEP");
    var madeAt = Instant.now().minus(Duration.ofHours(2)).truncatedTo(ChronoUnit.MICROS);

    // when
    var result = postTo(OpsRoutes.COOLDOWN_DEPOSIT_REPORT, held, EXTRA_TRANSFER_ID, "cooldown-report",
      objectMapper.writeValueAsString(new CooldownDepositReportRequest(madeAt, "SAR filed")));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    var answer = responseReader.read(result, OpsExtraDepositResponse.class);
    assertThat(answer.reportDue()).isFalse();
    assertThat(answer.reportMadeAt()).isEqualTo(madeAt);
    assertThat(recordOf(held).reportMadeAt()).isEqualTo(madeAt);
    assertThat(actionsOn(held)).extracting(OperatorActionResponse::action)
      .contains(OperatorActionType.RECORD_COOLDOWN_DEPOSIT_REPORT);
  }

  @Test
  void shouldRefuseAReportOfADepositNeverKept() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));

    // when
    var result = postTo(OpsRoutes.COOLDOWN_DEPOSIT_REPORT, held, EXTRA_TRANSFER_ID, "cooldown-report-no",
      objectMapper.writeValueAsString(new CooldownDepositReportRequest(Instant.now().minusSeconds(60), "SAR filed")));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.REPORT_NOT_DUE));
  }

  @Test
  void shouldRefuseAReportMadeInTheFuture() throws Exception {
    // given
    var held = exchanges.save(withHeldCooldownDeposit(uniqueCooledExchange(), ScreeningDecision.HOLD));

    // when
    var result = postTo(OpsRoutes.COOLDOWN_DEPOSIT_REPORT, held, EXTRA_TRANSFER_ID, "cooldown-report-future",
      objectMapper.writeValueAsString(new CooldownDepositReportRequest(Instant.now().plus(Duration.ofDays(1)),
        "SAR filed")));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.BAD_REQUEST.value(), ErrorCodes.INVALID_REQUEST));
  }

  private ComplianceRecordResponse recordOf(Exchange held, ScreeningResult result) {
    var amount = held.requireExtraDeposit(EXTRA_TRANSFER_ID).amount();
    return new ComplianceRecordResponse(held.publicId(), List.of(),
      List.of(new ComplianceRecordResponse.DepositScreening(cooldownScreeningReference(held),
        com.cryptoswap.compliance.api.model.Asset.valueOf(amount.asset().name()), held.depositAddress(),
        EXTRA_TRANSACTION_HASH, amount.value(), result, Decision.HOLD, Instant.parse("2026-12-08T10:00:00Z"))),
      List.of(), List.of());
  }

  private ExtraDeposit recordOf(Exchange exchange) {
    return exchanges.findByPublicId(exchange.publicId()).orElseThrow().requireExtraDeposit(EXTRA_TRANSFER_ID);
  }

  private static String body(String outcome) {
    return "{\"outcome\":\"%s\",\"reason\":\"%s\"}".formatted(outcome, REASON);
  }

  private MvcResult decide(Exchange exchange, String key, String outcome) throws Exception {
    return postTo(OpsRoutes.COOLDOWN_DEPOSIT_REVIEW_DECISION, exchange, EXTRA_TRANSFER_ID, key, body(outcome));
  }

  private MvcResult postTo(String route, Exchange exchange, String transferId, String key, String body)
    throws Exception {
    return mockMvc.perform(post(route, exchange.publicId(), transferId)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
  }

  private List<Object> codeOf(MvcResult result) throws Exception {
    return List.of(result.getResponse().getStatus(), responseReader.read(result, ApiError.class).code());
  }

  private List<OperatorActionResponse> actionsOn(Exchange exchange) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .param("subjectType", SubjectType.EXCHANGE.name())
      .param("subject", exchange.publicId().toString())).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ActionPage.class).content();
  }

  private int signals(Exchange exchange) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ? and record_type like ?", Integer.class,
      exchange.publicId().toString(), "%ExtraDepositSignalEntry"));
  }
}
