package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueCooledExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.uniquePostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withClosedAndDroppedExtraDepositRefused;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withFeeRefusedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withPostedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withReopenedExtraDepositPosted;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.extraDepositResponseOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.ExtraDepositCloseRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositRetryRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositReturnRequest;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class ExtraDepositControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String DESTINATION = "0x52908400098527886E0F7030069857D2E4169EE7";
  private static final String REASON = "Guest asked for it back";

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;

  @Autowired
  ExtraDepositControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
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
  void shouldOrderTheReturnLessTheFeeRecordTheActionAndSignalTheWorkflow() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    validAddress();
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.001")));

    // when
    var result = sendReturn(posted, "extra-return-1", DESTINATION);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    var stored = recordOf(posted);
    assertThat(stored.pendingOrder()).get().satisfies(order -> {
      assertThat(order.kind()).isEqualTo(ExtraDepositOrderKind.RETURN);
      assertThat(order.destinationAddress()).isEqualTo(DESTINATION);
      assertThat(Objects.requireNonNull(order.feeEstimate()).value()).isEqualByComparingTo("0.001");
    });
    assertThat(responseReader.read(result, OpsExtraDepositResponse.class)).isEqualTo(extraDepositResponseOf(stored));
    assertThat(actionsOn(posted)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETURN_EXTRA_DEPOSIT,
        SubjectType.EXCHANGE, posted.publicId().toString(),
        "extra deposit %s: %s".formatted(stored.publicId(), REASON), Instant.EPOCH));
    assertThat(signals(posted)).isEqualTo(1);
  }

  @Test
  void shouldAnswerTheSameOrderAgainWithoutRecordingIt() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    validAddress();
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.001")));
    var first = sendReturn(posted, "extra-return-replay", DESTINATION);

    // when
    var second = sendReturn(posted, "extra-return-replay", DESTINATION);

    // then
    assertThat(List.of(first.getResponse().getStatus(), second.getResponse().getStatus()))
      .containsExactly(HttpStatus.OK.value(), HttpStatus.OK.value());
    assertThat(actionsOn(posted)).hasSize(1);
    assertThat(signals(posted)).isEqualTo(1);
  }

  @Test
  void shouldRefuseTheSameKeyForAnotherAddress() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    validAddress();
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.001")));
    sendReturn(posted, "extra-return-reused", DESTINATION);

    // when
    var result = sendReturn(posted, "extra-return-reused", "0x1111111111111111111111111111111111111111");

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT.value());
    assertThat(actionsOn(posted)).hasSize(1);
  }

  @Test
  void shouldRefuseARecordStillConfirming() throws Exception {
    // given
    var confirming = exchanges.save(withConfirmingExtraDeposit(uniquePostedExchange()));

    // when
    var result = sendReturn(confirming, "extra-return-early", DESTINATION);

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.EXTRA_DEPOSIT_NOT_ACTIONABLE));
    assertThat(signals(confirming)).isZero();
    assertThat(actionsOn(confirming)).isEmpty();
  }

  @ParameterizedTest
  @EnumSource(value = Decision.class, names = {"HOLD", "REFUSE"})
  void shouldRefuseADestinationScreeningDoesNotClearAndRecordTheRefusal(Decision decision) throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    validAddress(decision);

    // when
    var result = sendReturn(posted, "extra-return-screened", DESTINATION);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(responseReader.read(result, ApiError.class)).extracting(ApiError::code, ApiError::message)
      .containsExactly(ErrorCodes.RETURN_DESTINATION_REFUSED,
        "The return destination cannot be used; give another address or contact support");
    assertThat(recordOf(posted).pendingOrder()).isEmpty();
    assertThat(signals(posted)).isZero();
    assertThat(actionsOn(posted)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETURN_DESTINATION_REFUSED,
        SubjectType.EXCHANGE, posted.publicId().toString(), REASON, Instant.EPOCH));
  }

  @Test
  void shouldAnswerUnavailableAndRecordNothingWhenComplianceServiceFails() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, DESTINATION, true, null, null));
    complianceService.stubScreeningFailureForAnyExchange(503);

    // when
    var result = sendReturn(posted, "extra-return-unscreened", DESTINATION);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
    assertThat(recordOf(posted).pendingOrder()).isEmpty();
    assertThat(actionsOn(posted)).isEmpty();
  }

  @Test
  void shouldRefuseAnAddressCustodyRefuses() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, DESTINATION, false,
      AddressRefusalReason.WRONG_FORMAT, null));

    // when
    var result = sendReturn(posted, "extra-return-invalid", DESTINATION);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(recordOf(posted).pendingOrder()).isEmpty();
    assertThat(signals(posted)).isZero();
  }

  @Test
  void shouldRefuseADepositNoLargerThanTheFee() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    validAddress();
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("2")));

    // when
    var result = sendReturn(posted, "extra-return-small", DESTINATION);

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.BAD_REQUEST.value(),
      ErrorCodes.DEPOSIT_BELOW_NETWORK_FEE));
    assertThat(signals(posted)).isZero();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 201})
  void shouldRefuseAReasonBlankOrTooLong(int length) throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));

    // when
    var result = postTo(OpsRoutes.CLOSE_EXTRA_DEPOSIT, posted.publicId(), depositIdOf(posted), "extra-close-invalid",
      objectMapper.writeValueAsString(new ExtraDepositCloseRequest("r".repeat(length))));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.BAD_REQUEST.value(), ErrorCodes.INVALID_REQUEST));
    assertThat(signals(posted)).isZero();
  }

  @Test
  void shouldAnswerNotFoundForAnUnknownDeposit() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));

    // when
    var result = postTo(OpsRoutes.CLOSE_EXTRA_DEPOSIT, posted.publicId(), UUID.randomUUID(), "extra-close-unknown",
      objectMapper.writeValueAsString(new ExtraDepositCloseRequest(REASON)));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.NOT_FOUND.value(), ErrorCodes.EXTRA_DEPOSIT_NOT_FOUND));
  }

  @ParameterizedTest
  @ValueSource(strings = {"return", "close"})
  void shouldRefuseAReturnOrACloseWhileTheFeePostingIsRefused(String kind) throws Exception {
    // given
    validAddress();
    var refused = exchanges.save(withFeeRefusedExtraDeposit(uniquePostedExchange()));
    var before = signals(refused);

    // when
    var result = "return".equals(kind)
      ? sendReturn(refused, "extra-fee-refused-return", DESTINATION)
      : postTo(OpsRoutes.CLOSE_EXTRA_DEPOSIT, refused.publicId(), depositIdOf(refused), "extra-fee-refused-close",
        objectMapper.writeValueAsString(new ExtraDepositCloseRequest(REASON)));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.EXTRA_DEPOSIT_NOT_ACTIONABLE));
    assertThat(signals(refused)).isEqualTo(before);
    assertThat(actionsOn(refused)).isEmpty();
    assertThat(recordOf(refused).getCurrentState()).isEqualTo(ExtraDeposit.Status.RETURN_FEE_POSTING_FAILED);
  }

  @Test
  void shouldRetryTheRefusedReversalOfAClosedRecordAtOnceAndRecordTheAction() throws Exception {
    // given
    var refused = exchanges.save(withClosedAndDroppedExtraDepositRefused(uniquePostedExchange()));
    var reference = refused.publicId() + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":DROPPED:2";

    // when
    var result = postTo(OpsRoutes.RETRY_EXTRA_DEPOSIT, refused.publicId(), depositIdOf(refused), "closed-retry-1",
      objectMapper.writeValueAsString(new ExtraDepositRetryRequest(REASON)));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(recordOf(refused).getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_TRIGGERED);
    assertThat(postingRequestsNamed(refused, reference)).isEqualTo(1);
    assertThat(signals(refused)).isZero();
    assertThat(actionsOn(refused)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETRY_EXTRA_DEPOSIT_STEP);
  }

  @Test
  void shouldRefuseAReturnOfAClosedRecordThatWasDropped() throws Exception {
    // given
    validAddress();
    var refused = exchanges.save(withClosedAndDroppedExtraDepositRefused(uniquePostedExchange()));
    var outboxBefore = outboxRecords(refused);

    // when
    var result = sendReturn(refused, "closed-dropped-return", DESTINATION);

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.EXTRA_DEPOSIT_NOT_ACTIONABLE));
    assertThat(actionsOn(refused)).isEmpty();
    assertThat(recordOf(refused).getCurrentState()).isEqualTo(ExtraDeposit.Status.DROP_POSTING_FAILED);
    assertThat(outboxRecords(refused)).isEqualTo(outboxBefore);
  }

  @Test
  void shouldCloseAPostedRecordAndRecordTheAction() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));

    // when
    var result = postTo(OpsRoutes.CLOSE_EXTRA_DEPOSIT, posted.publicId(), depositIdOf(posted), "extra-close-1",
      objectMapper.writeValueAsString(new ExtraDepositCloseRequest(REASON)));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(recordOf(posted).pendingOrder()).get().extracting(order -> order.kind())
      .isEqualTo(ExtraDepositOrderKind.CLOSE);
    assertThat(actionsOn(posted)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.CLOSE_EXTRA_DEPOSIT);
    assertThat(signals(posted)).isEqualTo(1);
  }

  @Test
  void shouldCloseAConfirmingRecordOnceTheCooldownHasEndedAndRecordTheAction() throws Exception {
    // given
    var confirming = exchanges.save(withConfirmingExtraDeposit(uniqueCooledExchange()));

    // when
    var result = postTo(OpsRoutes.CLOSE_EXTRA_DEPOSIT, confirming.publicId(), depositIdOf(confirming),
      "confirming-close-1", objectMapper.writeValueAsString(new ExtraDepositCloseRequest(REASON)));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(recordOf(confirming).pendingOrder()).get().extracting(order -> order.kind())
      .isEqualTo(ExtraDepositOrderKind.CLOSE);
    assertThat(actionsOn(confirming)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.CLOSE_EXTRA_DEPOSIT);
    assertThat(signals(confirming)).isEqualTo(1);
  }

  @Test
  void shouldRefuseToCloseAConfirmingRecordWhileTheCooldownHasNotStarted() throws Exception {
    // given
    var confirming = exchanges.save(withConfirmingExtraDeposit(uniquePostedExchange()));

    // when
    var result = postTo(OpsRoutes.CLOSE_EXTRA_DEPOSIT, confirming.publicId(), depositIdOf(confirming),
      "confirming-close-early", objectMapper.writeValueAsString(new ExtraDepositCloseRequest(REASON)));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.EXTRA_DEPOSIT_NOT_ACTIONABLE));
    assertThat(signals(confirming)).isZero();
    assertThat(actionsOn(confirming)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {OpsRoutes.RETURN_EXTRA_DEPOSIT, OpsRoutes.CLOSE_EXTRA_DEPOSIT})
  void shouldRefuseAReturnOrACloseOfAReopenedRecord(String route) throws Exception {
    // given
    validAddress();
    var reopened = exchanges.save(withReopenedExtraDepositPosted(uniqueCooledExchange(), PostingOutcome.POSTED));
    var outboxBefore = outboxRecords(reopened);
    var body = route.equals(OpsRoutes.RETURN_EXTRA_DEPOSIT)
      ? objectMapper.writeValueAsString(new ExtraDepositReturnRequest(DESTINATION, REASON))
      : objectMapper.writeValueAsString(new ExtraDepositCloseRequest(REASON));

    // when
    var result = postTo(route, reopened.publicId(), depositIdOf(reopened), "reopened-order", body);

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(), ErrorCodes.EXTRA_DEPOSIT_NOT_ACTIONABLE));
    assertThat(actionsOn(reopened)).isEmpty();
    assertThat(outboxRecords(reopened)).isEqualTo(outboxBefore);
  }

  @Test
  void shouldRetryTheRefusedPostingOfAReopenedRecordAtOnceAndRecordTheAction() throws Exception {
    // given
    var refused = exchanges.save(withReopenedExtraDepositPosted(uniqueCooledExchange(), PostingOutcome.REFUSED));
    var reference = refused.publicId() + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":DEPOSIT:2";

    // when
    var result = postTo(OpsRoutes.RETRY_EXTRA_DEPOSIT, refused.publicId(), depositIdOf(refused), "reopened-retry-1",
      objectMapper.writeValueAsString(new ExtraDepositRetryRequest(REASON)));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    assertThat(recordOf(refused).getCurrentState()).isEqualTo(ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED);
    assertThat(postingRequestsNamed(refused, reference)).isEqualTo(1);
    assertThat(signals(refused)).isZero();
    assertThat(actionsOn(refused)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETRY_EXTRA_DEPOSIT_STEP);
  }

  @Test
  void shouldRefuseARetryWithNothingToRetry() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));

    // when
    var result = postTo(OpsRoutes.RETRY_EXTRA_DEPOSIT, posted.publicId(), depositIdOf(posted), "extra-retry-1",
      objectMapper.writeValueAsString(new ExtraDepositRetryRequest(REASON)));

    // then
    assertThat(codeOf(result)).isEqualTo(List.of(HttpStatus.CONFLICT.value(),
      ErrorCodes.EXTRA_DEPOSIT_RETRY_NOT_OFFERED));
    assertThat(actionsOn(posted)).isEmpty();
  }

  @Test
  void shouldRollTheOrderBackWhenItsOperatorActionCannotBeWritten() throws Exception {
    // given
    var posted = exchanges.save(withPostedExtraDeposit(uniquePostedExchange()));
    jdbcTemplate.update("insert into exchange_operator_action (id, public_id, operator, action, subject_type, subject, "
      + "reason, acted_at, idempotency_key) values (?, ?, ?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID().toString(),
      UUID.randomUUID().toString(), ALICE, OperatorActionType.CLOSE_EXTRA_DEPOSIT.name(), SubjectType.EXCHANGE.name(),
      posted.publicId().toString(), "taken", Timestamp.from(Instant.now()), "extra-close-taken");

    // when
    var result = postTo(OpsRoutes.CLOSE_EXTRA_DEPOSIT, posted.publicId(), depositIdOf(posted), "extra-close-taken",
      objectMapper.writeValueAsString(new ExtraDepositCloseRequest(REASON)));

    // then
    assertThat(result.getResponse().getStatus()).isGreaterThanOrEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(recordOf(posted).pendingOrder()).isEmpty();
    assertThat(signals(posted)).isZero();
  }

  private void validAddress() {
    validAddress(Decision.PROCEED);
  }

  private void validAddress(Decision screening) {
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, DESTINATION, true, null, null));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH, DESTINATION,
      screening);
  }

  private static UUID depositIdOf(Exchange exchange) {
    return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
  }

  private ExtraDeposit recordOf(Exchange exchange) {
    return exchanges.findByPublicId(exchange.publicId()).orElseThrow().requireExtraDeposit(EXTRA_TRANSFER_ID);
  }

  private MvcResult sendReturn(Exchange exchange, String key, String destination) throws Exception {
    return postTo(OpsRoutes.RETURN_EXTRA_DEPOSIT, exchange.publicId(), depositIdOf(exchange), key,
      objectMapper.writeValueAsString(new ExtraDepositReturnRequest(destination, REASON)));
  }

  private MvcResult postTo(String route, UUID exchangeId, UUID depositId, String key, String body) throws Exception {
    return mockMvc.perform(post(route, exchangeId, depositId)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
  }

  private List<Object> codeOf(MvcResult result) throws Exception {
    return List.of(result.getResponse().getStatus(),
      responseReader.read(result, ApiError.class).code());
  }

  private List<OperatorActionResponse> actionsOn(Exchange exchange) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .param("subjectType", SubjectType.EXCHANGE.name())
      .param("subject", exchange.publicId().toString())).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ActionPage.class).content();
  }

  private int outboxRecords(Exchange exchange) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ?", Integer.class,
      exchange.publicId().toString()));
  }

  private int postingRequestsNamed(Exchange exchange, String reference) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ? and payload like ?", Integer.class,
      exchange.publicId().toString(), "%\"" + reference + "\"%"));
  }

  private int signals(Exchange exchange) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ? and record_type like ?", Integer.class,
      exchange.publicId().toString(), "%ExtraDepositSignalEntry"));
  }
}
