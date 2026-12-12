package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueExpiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMoveFailedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.uniqueHoldingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.uniqueFinishedExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.exchangeResponseOf;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_OPERATOR_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundUnavailableExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.uniqueRefundScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.uniqueRefundScreeningStoppedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.fixtures.InvalidSetRefundAddressRequestProvider;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class OperatorRefundAddressControllerIntegrationTest extends RestControllerAbstractTest {

  private static final ValidateAddressRequest VALIDATE_OPERATOR_ADDRESS = new ValidateAddressRequest(AssetCode.BTC,
    OTHER_REFUND_ADDRESS);

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private record Refusal(int status, String code) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final ExchangeRepository exchanges;

  @Autowired
  OperatorRefundAddressControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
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

  @Nested
  class WhenSetting {

    @Test
    void shouldReplaceTheAddressBeforeARefundAndRecordTheAction() throws Exception {
      // given
      var created = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
      validAddress();

      // when
      var result = setRefundAddress(created.publicId(), "op-refund-1", OTHER_REFUND_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      var expected = created.setRefundAddress(order("op-refund-1")).exchange();
      assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
        .isEqualTo(exchangeResponseOf(expected));
      assertThat(exchanges.findByPublicId(created.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(expected);
      assertThat(actionsOn(created)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.SET_REFUND_ADDRESS, SubjectType.EXCHANGE,
          created.publicId().toString(), SOME_OPERATOR_REFUND_REASON, Instant.EPOCH));
      assertThat(refundAddressSignals(created)).isZero();
    }

    @Test
    void shouldPutTheAddressOnFileOfAnExchangeWaitingForOne() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      validAddress();

      // when
      var result = setRefundAddress(pending.publicId(), "op-refund-pending", OTHER_REFUND_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
        .isEqualTo(exchangeResponseOf(pending.setRefundAddress(order("op-refund-pending")).exchange()));
      assertThat(refundAddressSignals(pending)).isEqualTo(1);
    }

    @Test
    void shouldPutTheAddressOnFileOfAnExchangeWhoseRefundScreeningStopped() throws Exception {
      // given
      var stopped = exchanges.save(uniqueRefundScreeningStoppedExchange());
      validAddress();

      // when
      var result = setRefundAddress(stopped.publicId(), "op-refund-screening-stopped", OTHER_REFUND_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
        .isEqualTo(exchangeResponseOf(stopped.setRefundAddress(order("op-refund-screening-stopped")).exchange()));
      assertThat(refundAddressSignals(stopped)).isEqualTo(1);
    }

    @Test
    void shouldReplaceAnAddressHeldAfterTheMoveAndTellTheWorkflow() throws Exception {
      // given
      var held = exchanges.save(uniqueHoldingHeldExchange());
      validAddress();

      // when
      var result = setRefundAddress(held.publicId(), "op-refund-held", OTHER_REFUND_ADDRESS);

      // then
      assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
        .isEqualTo(exchangeResponseOf(held.setRefundAddress(order("op-refund-held")).exchange()));
      assertThat(refundAddressSignals(held)).isEqualTo(1);
    }

    @Test
    void shouldPutTheAddressOnFileOfAnExpiredExchangeWithADepositInTheHoldingWallet() throws Exception {
      // given
      var moved = exchanges.save(withMovedCooldownDeposit(
        exchanges.save(uniqueExpiredCoolingExchangeWithoutRefundAddress())));
      validAddress();

      // when
      var result = setRefundAddress(moved.publicId(), "op-refund-later-deposit", OTHER_REFUND_ADDRESS);

      // then
      assertThat(responseReader.read(result, OpsExchangeResponse.class)).usingRecursiveComparison()
        .isEqualTo(exchangeResponseOf(moved.setRefundAddress(order("op-refund-later-deposit")).exchange()));
    }

    @ParameterizedTest
    @MethodSource("com.cryptoswap.exchange.application.controller.ops.OperatorRefundAddressControllerIntegrationTest#tooLate")
    void shouldRefuseAnExchangeThatTakesNoAddressNow(String name, Exchange exchange) throws Exception {
      // given
      var saved = exchanges.save(exchange);

      // when
      var result = setRefundAddress(saved.publicId(), "op-too-late", OTHER_REFUND_ADDRESS);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.REFUND_ADDRESS_NOT_SETTABLE,
        "Exchange %s takes no Refund Address now".formatted(saved.publicId()));
      assertThat(custodyService.validations()).isZero();
      assertUnchanged(saved);
    }

    @Test
    void shouldRefuseAnAddressNotValidForTheAssetSent() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, OTHER_REFUND_ADDRESS, false,
        AddressRefusalReason.WRONG_FORMAT, "Not a Bitcoin address"));

      // when
      var result = setRefundAddress(pending.publicId(), "op-bad-address", OTHER_REFUND_ADDRESS);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REFUND_ADDRESS,
        "The Refund Address is not a valid BTC address: it does not have the format of an address on the Bitcoin "
          + "network");
      assertUnchanged(pending);
    }

    @ParameterizedTest
    @EnumSource(value = Decision.class, names = {"HOLD", "REFUSE"})
    void shouldRefuseAnAddressScreeningDoesNotClearAndRecordNothing(Decision decision) throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      validAddress(decision);

      // when
      var result = setRefundAddress(pending.publicId(), "op-refund-screened", OTHER_REFUND_ADDRESS);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.REFUND_ADDRESS_REFUSED,
        "The Refund Address cannot be used for an Exchange; give another address or contact support");
      assertUnchanged(pending);
    }

    @Test
    void shouldAnswerUnavailableWhenCustodyServiceGivesNoAnswer() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      custodyService.stubValidationFault(VALIDATE_OPERATOR_ADDRESS);

      // when
      var result = setRefundAddress(pending.publicId(), "op-no-custody", OTHER_REFUND_ADDRESS);

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
      assertUnchanged(pending);
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchange() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = setRefundAddress(unknown, "op-unknown", OTHER_REFUND_ADDRESS);

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID %s".formatted(unknown));
    }

    @Test
    void shouldRefuseTheGuestsFormAfterTheOperator() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      validAddress();
      setRefundAddress(pending.publicId(), "op-before-guest", OTHER_REFUND_ADDRESS);

      // when
      var result = mockMvc.perform(post(GuestRoutes.REFUND_ADDRESS, pending.publicId())
        .contentType(MediaType.APPLICATION_JSON)
        .header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
        .content(objectMapper.writeValueAsString(REFUND_ADDRESS_REQUEST))).andReturn();

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.REFUND_ADDRESS_NOT_WANTED,
        "Exchange %s wants no Refund Address".formatted(pending.publicId()));
      assertThat(exchanges.findByPublicId(pending.publicId())).get().extracting(Exchange::refundAddress)
        .isEqualTo(OTHER_REFUND_ADDRESS);
    }
  }

  @Nested
  class WhenTheRequestIsInvalid {

    @ParameterizedTest
    @ArgumentsSource(InvalidSetRefundAddressRequestProvider.class)
    void shouldRefuseTheFieldAtFaultAndRecordNothing(SetRefundAddressRequest request,
      Map<String, List<String>> errors) throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postRefundAddress(pending.publicId(), ALICE_KEY, "op-invalid",
        objectMapper.writeValueAsString(request));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertUnchanged(pending);
    }

    @Test
    void shouldRefuseAReasonThatIsNotWellFormedUnicode() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postRefundAddress(pending.publicId(), ALICE_KEY, "op-surrogate",
        "{\"refundAddress\": \"" + OTHER_REFUND_ADDRESS + "\", \"reason\": \"Guest \\ud800 lost it\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("reason", List.of("must be well-formed Unicode")));
      assertUnchanged(pending);
    }

    @Test
    void shouldRefuseAnAddressThatIsNotWellFormedUnicode() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postRefundAddress(pending.publicId(), ALICE_KEY, "op-surrogate-address",
        "{\"refundAddress\": \"bc1q\\ud800guest\", \"reason\": \"" + SOME_OPERATOR_REFUND_REASON + "\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("refundAddress", List.of("must be well-formed Unicode")));
      assertThat(custodyService.validations()).isZero();
      assertUnchanged(pending);
    }

    @ParameterizedTest
    @CsvSource({"ab", "a23456789012345678901234567890123456z", "'op key'", "op-é1"})
    void shouldRefuseAKeyThatIsNotThreeToThirtySixVisibleCharacters(String key) throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postRefundAddress(pending.publicId(), ALICE_KEY, key,
        body(OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be 3 to 36 visible ASCII characters");
      assertUnchanged(pending);
    }

    @Test
    void shouldRefuseARequestWithoutAKey() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = postRefundAddress(pending.publicId(), ALICE_KEY, null,
        body(OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
      assertUnchanged(pending);
    }

    @Test
    void shouldRefuseAPathIdThatIsNotAUuid() throws Exception {
      // when
      var result = mockMvc.perform(post("/ops/v1/exchanges/not-a-uuid/refund-address")
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY)).header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-path")
        .contentType(MediaType.APPLICATION_JSON).content(body(OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON)))
        .andReturn();

      // then
      assertThat(new Refusal(result.getResponse().getStatus(), responseReader.read(result, ApiError.class).code()))
        .isEqualTo(new Refusal(HttpStatus.BAD_REQUEST.value(), ErrorCodes.INVALID_REQUEST));
    }

    @Test
    void shouldRefuseTheRequestWithoutAnOperatorKey() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());

      // when
      var result = mockMvc.perform(post(OpsRoutes.EXCHANGE_REFUND_ADDRESS, pending.publicId())
        .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-no-operator").contentType(MediaType.APPLICATION_JSON)
        .content(body(OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON))).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
      assertUnchanged(pending);
    }
  }

  @Nested
  class WhenSentAgain {

    @Test
    void shouldAnswerAReplayAndRecordOneAction() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      validAddress();
      var first = setRefundAddress(pending.publicId(), "op-replay", OTHER_REFUND_ADDRESS);

      // when
      var second = setRefundAddress(pending.publicId(), "op-replay", OTHER_REFUND_ADDRESS);

      // then
      assertThat(List.of(first.getResponse().getStatus(), second.getResponse().getStatus()))
        .containsExactly(HttpStatus.OK.value(), HttpStatus.OK.value());
      assertThat(responseReader.read(second, OpsExchangeResponse.class))
        .isEqualTo(responseReader.read(first, OpsExchangeResponse.class));
      assertThat(custodyService.validations()).isEqualTo(1);
      assertThat(actionsOn(pending)).hasSize(1);
      assertThat(refundAddressSignals(pending)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq, Guest lost the link",
      "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4, Another reason"})
    void shouldRefuseAKeyReusedWithAnotherAddressOrReason(String address, String reason) throws Exception {
      // given
      var created = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
      validAddress();
      setRefundAddress(created.publicId(), "op-reused", OTHER_REFUND_ADDRESS);
      var set = exchanges.findByPublicId(created.publicId()).orElseThrow();

      // when
      var result = postRefundAddress(created.publicId(), ALICE_KEY, "op-reused", body(address, reason));

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key op-reused was already used for a different Refund Address");
      assertThat(exchanges.findByPublicId(created.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(set);
    }
  }

  @Nested
  class WhenTheActionCannotBeRecorded {

    private static final String REFUSED_REASON = "The audit trail refuses this reason";

    @BeforeEach
    void refuseOneReason() {
      jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_refund_reason "
        + "check (reason <> '" + REFUSED_REASON + "')");
    }

    @AfterEach
    void acceptEveryReason() {
      jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_refund_reason");
    }

    @Test
    void shouldLeaveTheExchangeAsItWas() throws Exception {
      // given
      var pending = exchanges.save(uniqueRefundAddressMissingExchange());
      validAddress();

      // when
      var result = postRefundAddress(pending.publicId(), ALICE_KEY, "op-refused",
        body(OTHER_REFUND_ADDRESS, REFUSED_REASON));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertUnchanged(pending);
    }
  }

  static Stream<Arguments> tooLate() {
    var given = uniqueRefundAddressMissingExchange().giveRefundAddress(SOME_REFUND_ADDRESS,
      new IdempotencyKey(UUID.randomUUID())).exchange();
    return Stream.of(
      Arguments.of("REFUND_TRIGGERED", uniqueRefundingExchange()),
      Arguments.of("REFUND_SCREENING_TRIGGERED", uniqueRefundScreeningExchange()),
      Arguments.of("REFUND_UNAVAILABLE", uniqueRefundUnavailableExchange()),
      Arguments.of("Finished", uniqueFinishedExchange()),
      Arguments.of("Refund Pending with the Guest's address", given),
      Arguments.of("Expired with only a failed move waiting",
        withMoveFailedCooldownDeposit(uniqueExpiredCoolingExchangeWithoutRefundAddress())));
  }

  private static RefundAddressOrder order(String key) {
    return new RefundAddressOrder(key, OTHER_REFUND_ADDRESS, SOME_OPERATOR_REFUND_REASON);
  }

  private void validAddress() {
    validAddress(Decision.PROCEED);
  }

  private void validAddress(Decision screening) {
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, OTHER_REFUND_ADDRESS, true, null,
      null));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC,
      OTHER_REFUND_ADDRESS, screening);
  }

  private MvcResult setRefundAddress(UUID exchangeId, String key, String address) throws Exception {
    return postRefundAddress(exchangeId, ALICE_KEY, key, body(address, SOME_OPERATOR_REFUND_REASON));
  }

  private String body(String address, String reason) {
    return objectMapper.writeValueAsString(new SetRefundAddressRequest(address, reason));
  }

  private MvcResult postRefundAddress(UUID exchangeId, String operatorKey, @Nullable String key, String body)
    throws Exception {
    var request = post(OpsRoutes.EXCHANGE_REFUND_ADDRESS, exchangeId)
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
    assertThat(refundAddressSignals(exchange)).isZero();
  }

  private int refundAddressSignals(Exchange exchange) {
    return Objects.requireNonNull(jdbcTemplate.queryForObject(
      "select count(*) from exchange_outbox_record where record_key = ? and record_type like ?", Integer.class,
      exchange.publicId().toString(), "%RefundAddressSignalEntry"));
  }
}
