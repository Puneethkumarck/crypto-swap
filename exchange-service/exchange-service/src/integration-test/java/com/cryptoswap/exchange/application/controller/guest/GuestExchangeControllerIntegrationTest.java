package com.cryptoswap.exchange.application.controller.guest;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.APPROVAL_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.approvalRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.awaitingApprovalExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.delayedExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.finishedExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundAddressRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.verifyingExchangeResponse;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.uniqueAwaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueExpiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY_HASHER;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.VALIDATE_RECIPIENT;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.VALIDATE_REFUND;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.valid;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.depositSeen;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMoveFailedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withWaitingCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.uniqueHoldingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.paidOut;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.uniquePayingOutExchange;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.uniqueReturnAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refunded;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundUnavailableExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.uniqueRefundingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.uniqueRefundScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.uniqueRefundScreeningStoppedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screened;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.uniqueScreeningExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.uniqueSweepingExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.ApprovalAnswer;
import com.cryptoswap.exchange.api.model.ApprovalDecision;
import com.cryptoswap.exchange.api.model.ApprovalRequest;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.RefundAddressRequest;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.common.model.Sha256;
import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import com.cryptoswap.exchange.domain.creationpause.CreationPauseCommandHandler;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.exchange.ActionTokenGenerator;
import com.cryptoswap.exchange.domain.exchange.ActionTokenRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenPurpose;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.IssuedActionToken;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.fixtures.InvalidApprovalRequestProvider;
import com.cryptoswap.exchange.test.fixtures.InvalidCreateExchangeRequestProvider;
import com.cryptoswap.exchange.test.fixtures.InvalidRefundAddressRequestProvider;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class GuestExchangeControllerIntegrationTest extends RestControllerAbstractTest {

  private final JdbcTemplate jdbcTemplate;
  private final CreationPauseCommandHandler pauses;
  private final ExchangeRepository exchanges;
  private final ActionTokenRepository tokens;
  private final ActionTokenGenerator tokenGenerator;
  private String key;
  private String clientIp;

  @Autowired
  GuestExchangeControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
    CreationPauseCommandHandler pauses, ExchangeRepository exchanges, ActionTokenRepository tokens,
    ActionTokenGenerator tokenGenerator) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.pauses = pauses;
    this.exchanges = exchanges;
    this.tokens = tokens;
    this.tokenGenerator = tokenGenerator;
  }

  @BeforeEach
  void newKey() {
    key = UUID.randomUUID().toString();
    clientIp = uniqueClientIp();
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC,
      SOME_REFUND_ADDRESS, Decision.PROCEED);
  }

  @Nested
  class WhenEveryCheckPasses {

    @BeforeEach
    void stubTheCalledServices() {
      givenEveryCheckPasses();
    }

    @Test
    void shouldCreateTheExchangeInWaiting() throws Exception {
      // given
      var before = Instant.now();

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      var actual = responseReader.read(result, ExchangeResponse.class);
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
      assertThat(actual).usingRecursiveComparison().ignoringFields("exchangeId", "depositDeadline")
        .isEqualTo(exchangeResponse(actual.exchangeId(), actual.depositDeadline()));
      assertThat(actual.exchangeId().version()).isEqualTo(4);
      assertThat(actual.depositDeadline()).isBetween(before.plus(Duration.ofHours(24)),
        Instant.now().plus(Duration.ofHours(24)));
    }

    @Test
    void shouldRecordTheWebChannelAndOnlyTheHashOfTheSecret() throws Exception {
      // given
      var created = responseReader.read(create(key, CREATE_EXCHANGE_REQUEST), ExchangeResponse.class);

      // when
      var actual = jdbcTemplate.queryForMap("select channel, action_secret_hash from exchange where public_id = ?",
        created.exchangeId().toString());

      // then
      assertThat(actual).isEqualTo(Map.of("channel", "WEB", "action_secret_hash", Sha256.hex(SOME_ACTION_SECRET)));
    }

    @Test
    void shouldAnswerAReplayWithTheSameExchangeAndAskNothingAgain() throws Exception {
      // given
      var first = create(key, CREATE_EXCHANGE_REQUEST);
      var created = responseReader.read(first, ExchangeResponse.class);

      // when
      var replay = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertThat(replay.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(replay, ExchangeResponse.class)).isEqualTo(created);
      assertThat(custodyService.validations(VALIDATE_RECIPIENT)).isEqualTo(1);
      assertThat(custodyService.assignedExchangeIds()).containsExactly(created.exchangeId());
    }

    @Test
    void shouldRefuseTheSameKeyWithAnotherRequest() throws Exception {
      // given
      create(key, CREATE_EXCHANGE_REQUEST);
      var other = createExchangeRequestBuilder().amount("0.6").build();

      // when
      var result = create(key, other);

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key %s was already used for a different request".formatted(key));
    }

    @Test
    void shouldNeverAnswerTheSecretOrItsHash() throws Exception {
      // given
      var created = create(key, CREATE_EXCHANGE_REQUEST);
      var replayed = create(key, CREATE_EXCHANGE_REQUEST);
      var exchangeId = responseReader.read(created, ExchangeResponse.class).exchangeId();

      // when
      var read = mockMvc.perform(get(GuestRoutes.EXCHANGE, exchangeId)).andReturn();

      // then
      assertThat(String.join("", created.getResponse().getContentAsString(),
        replayed.getResponse().getContentAsString(), read.getResponse().getContentAsString()))
        .doesNotContain(SOME_ACTION_SECRET)
        .doesNotContain(Sha256.hex(SOME_ACTION_SECRET));
    }

    @Test
    void shouldLeaveTheDepositOutBeforeOneIsRecorded() throws Exception {
      // given
      var created = create(key, CREATE_EXCHANGE_REQUEST);
      var exchangeId = responseReader.read(created, ExchangeResponse.class).exchangeId();

      // when
      var read = mockMvc.perform(get(GuestRoutes.EXCHANGE, exchangeId)).andReturn();

      // then
      assertThat(String.join("", created.getResponse().getContentAsString(),
        read.getResponse().getContentAsString()))
        .doesNotContain("\"deposit\"");
    }

    @Test
    void shouldReadTheExchangeByItsExchangeId() throws Exception {
      // given
      var created = responseReader.read(create(key, CREATE_EXCHANGE_REQUEST), ExchangeResponse.class);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, created.exchangeId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(created);
    }

    @Test
    void shouldNotValidateARefundAddressThatWasNotGiven() throws Exception {
      // given
      var request = createExchangeRequestBuilder().refundAddress(null).build();

      // when
      var result = create(key, request);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
      assertThat(custodyService.validations(VALIDATE_REFUND)).isZero();
    }
  }

  @Nested
  class WhenACheckRefuses {

    @Test
    void shouldRefuseAnInvalidRecipientAddressBeforeScreening() throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, SOME_RECIPIENT_ADDRESS, false,
        AddressRefusalReason.WRONG_FORMAT, "Not an Ethereum address"));

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_RECIPIENT_ADDRESS,
        "The Recipient Address is not a valid ETH address: it does not have the format of an address on the "
          + "Ethereum network");
      assertNothingTakenOrRecorded();
      assertThat(complianceService.screenings()).isZero();
    }

    @Test
    void shouldRefuseAnInvalidRefundAddress() throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, SOME_REFUND_ADDRESS, false,
        AddressRefusalReason.NOT_VALID_ON_NETWORK, "Bad checksum"));

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REFUND_ADDRESS,
        "The Refund Address is not a valid BTC address: it fails the Bitcoin network's check, which is often a "
          + "typing mistake");
      assertNothingTakenOrRecorded();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HOLD", "REFUSE"})
    void shouldRefuseARecipientAddressScreeningDoesNotLetThrough(Decision decision) throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
        SOME_RECIPIENT_ADDRESS, decision);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.RECIPIENT_ADDRESS_REFUSED,
        "The Recipient Address cannot be used for an Exchange; give another address or contact support");
      assertNothingTakenOrRecorded();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HOLD", "REFUSE"})
    void shouldRefuseARefundAddressScreeningDoesNotLetThrough(Decision decision) throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
        SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
      complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC,
        SOME_REFUND_ADDRESS, decision);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.REFUND_ADDRESS_REFUSED,
        "The Refund Address cannot be used for an Exchange; give another address or contact support");
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldRefuseAPairWithTheSameAssetOnBothSidesAskingNoOne() throws Exception {
      // given
      var request = createExchangeRequestBuilder().receive(com.cryptoswap.exchange.api.model.Asset.BTC).build();

      // when
      var result = create(key, request);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNSUPPORTED_PAIR,
        "A pair needs two different Assets, got BTC and BTC");
      assertThat(venueService.quoteQueries()).isZero();
      assertThat(custodyService.validations()).isZero();
    }

    @Test
    void shouldRefuseAnAmountBelowTheMinimumBeforeAnyAddressCheck() throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      var request = createExchangeRequestBuilder().amount("0.0001").build();

      // when
      var result = create(key, request);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.BELOW_MINIMUM,
        "The amount to send is below the minimum of 0.00010061 BTC");
      assertThat(custodyService.validations()).isZero();
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldRefuseAnUnknownAssetInTheBody() throws Exception {
      // given
      var body = objectMapper.writeValueAsString(CREATE_EXCHANGE_REQUEST).replace("\"BTC\"", "\"DOGE\"");

      // when
      var result = mockMvc.perform(post(GuestRoutes.EXCHANGES).header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, key)
        .header(GuestRoutes.CLIENT_IP_HEADER, clientIp).contentType(MediaType.APPLICATION_JSON).content(body))
        .andReturn();

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.UNKNOWN_ASSET,
        "Unknown Asset; the Assets are BTC, ETH, USDT and USDC");
    }

    @ParameterizedTest
    @ArgumentsSource(InvalidCreateExchangeRequestProvider.class)
    void shouldRefuseAMalformedRequestNamingTheFieldAndAskingNoOne(CreateExchangeRequest request,
      Map<String, List<String>> errors) throws Exception {
      // when
      var result = create(key, request);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertThat(venueService.quoteQueries()).isZero();
    }
  }

  @Nested
  class ClientAddressTests {

    @Test
    void shouldRefuseACreationWithNoClientAddressBeforeAnythingIsRecorded() throws Exception {
      // given
      givenEveryCheckPasses();

      // when
      var result = create(key, null, CREATE_EXCHANGE_REQUEST, Map.of());

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'X-Client-IP' is not present.");
      assertThat(venueService.quoteQueries()).isZero();
      assertThat(creationRequestsWithKey()).isZero();
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldIgnoreForwardedHeadersWhenTheClientAddressIsMissing() throws Exception {
      // given
      givenEveryCheckPasses();

      // when
      var result = create(key, null, CREATE_EXCHANGE_REQUEST,
        Map.of("X-Forwarded-For", "203.0.113.7", "Forwarded", "for=203.0.113.7"));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'X-Client-IP' is not present.");
      assertNothingTakenOrRecorded();
    }

    @ParameterizedTest
    @ValueSource(strings = {"example.com", "198.51.100.4, 203.0.113.7", "999.1.1.1", "fe80::1%eth0"})
    void shouldRefuseAValueThatIsNotOneAddressWithoutRepeatingIt(String value) throws Exception {
      // given
      givenEveryCheckPasses();

      // when
      var result = create(key, value, CREATE_EXCHANGE_REQUEST, Map.of());

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The X-Client-IP header must hold one IP address");
      assertThat(result.getResponse().getContentAsString()).doesNotContain(value);
      assertThat(venueService.quoteQueries()).isZero();
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldRefuseAnEmptyClientAddress() throws Exception {
      // when
      var result = create(key, "", CREATE_EXCHANGE_REQUEST, Map.of());

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The X-Client-IP header must hold one IP address");
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldStoreOnlyTheKeyOfTheAddressAndAnswerNeither() throws Exception {
      // given
      givenEveryCheckPasses();

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      var body = result.getResponse().getContentAsString();
      var stored = jdbcTemplate.queryForObject("select creation_ip_key from exchange where idempotency_key = ?",
        String.class, key);
      assertThat(stored).isEqualTo(ipKeyOf(clientIp));
      assertThat(body).doesNotContain(clientIp).doesNotContain(ipKeyOf(clientIp));
      var exchangeId = responseReader.read(result, ExchangeResponse.class).exchangeId().toString();
      var outboxPayloads = jdbcTemplate.queryForList(
        "select payload from exchange_outbox_record where payload like ?", String.class, "%" + exchangeId + "%");
      assertThat(outboxPayloads).isNotEmpty().noneMatch(payload -> payload.contains(ipKeyOf(clientIp))
        || payload.contains(clientIp));
      var searchColumns = jdbcTemplate.queryForList("select column_name from information_schema.columns "
        + "where table_schema = database() and table_name = 'exchange_search_view'", String.class);
      assertThat(searchColumns).isNotEmpty().noneMatch(column -> column.equalsIgnoreCase("creation_ip_key"));
    }
  }

  @Nested
  class CreationLimitTests {

    @Test
    void shouldRefuseTheAttemptPastTheRateLimitAskingNoOtherService() throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, SOME_RECIPIENT_ADDRESS, false,
        AddressRefusalReason.WRONG_FORMAT, "Not an Ethereum address"));
      for (var attempt = 0; attempt < 3; attempt++) {
        create(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST);
      }
      var quotes = venueService.quoteQueries();

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.CREATION_RATE_LIMITED,
        "Too many Exchanges were started from your connection recently; try again later");
      assertThat(venueService.quoteQueries()).isEqualTo(quotes);
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldCountTheClientAddressWhateverTheForwardedHeadersSay() throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, SOME_RECIPIENT_ADDRESS, false,
        AddressRefusalReason.WRONG_FORMAT, "Not an Ethereum address"));
      for (var attempt = 0; attempt < 3; attempt++) {
        create(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST);
      }

      // when
      var result = create(key, clientIp, CREATE_EXCHANGE_REQUEST, Map.of("X-Forwarded-For", uniqueClientIp()));

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.CREATION_RATE_LIMITED,
        "Too many Exchanges were started from your connection recently; try again later");
    }

    @Test
    void shouldAdmitAnotherAddressWhileOneIsOverTheRateLimit() throws Exception {
      // given
      givenEveryCheckPasses();
      for (var attempt = 0; attempt < 3; attempt++) {
        jdbcTemplate.update("insert into exchange_creation_attempt (id, ip_key, attempted_at) values (?, ?, ?)",
          UUID.randomUUID().toString(), ipKeyOf(clientIp), java.sql.Timestamp.from(Instant.now()));
      }

      // when
      var result = create(key, uniqueClientIp(), CREATE_EXCHANGE_REQUEST, Map.of());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
    }

    @Test
    void shouldRefuseOnceTwoExchangesOfTheAddressWaitForADeposit() throws Exception {
      // given
      givenEveryCheckPasses();
      create(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST);
      create(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.TOO_MANY_OPEN_EXCHANGES,
        "Too many Exchanges started from your connection are waiting for a deposit; send a deposit to one of them "
          + "or wait for them to expire");
      assertThat(exchangesWithKey()).isZero();
    }

    @Test
    void shouldAdmitAgainOnceAnExchangeOfTheAddressIsFunded() throws Exception {
      // given
      givenEveryCheckPasses();
      var first = responseReader.read(create(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST),
        ExchangeResponse.class);
      create(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST);
      var waiting = exchanges.findByPublicId(first.exchangeId()).orElseThrow();
      exchanges.save(depositSeen(waiting, seenDeposit(0), REQUIRED_CONFIRMATIONS).getLast().exchange());

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
    }

    @Test
    void shouldNotCountAReplayAsAnAttempt() throws Exception {
      // given
      givenEveryCheckPasses();
      var created = responseReader.read(create(key, CREATE_EXCHANGE_REQUEST), ExchangeResponse.class);
      for (var replay = 0; replay < 3; replay++) {
        create(key, CREATE_EXCHANGE_REQUEST);
      }

      // when
      var actual = responseReader.read(create(key, CREATE_EXCHANGE_REQUEST), ExchangeResponse.class);

      // then
      assertThat(actual).isEqualTo(created);
      assertThat(attemptsOf(clientIp)).isEqualTo(1);
    }

    @Test
    void shouldNotCountAPausedCreationAsAnAttempt() throws Exception {
      // given
      givenEveryCheckPasses();
      pauses.pause(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON);

      try {
        // when
        var result = create(key, CREATE_EXCHANGE_REQUEST);

        // then
        assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.CREATION_PAUSED,
          "Creation of new Exchanges is paused for BTC to ETH; try again later");
        assertThat(attemptsOf(clientIp)).isZero();
      } finally {
        jdbcTemplate.update("delete from exchange_creation_pause");
        jdbcTemplate.update("delete from exchange_operator_action");
      }
    }
  }

  @Nested
  class IdempotencyKeyTests {

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "c232ab00-9414-11ec-b3c8-9f6bdeced846"})
    void shouldRefuseAKeyThatIsNotARandomUuid(String badKey) throws Exception {
      // when
      var result = create(badKey, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be a random (version 4) UUID");
      assertThat(venueService.quoteQueries()).isZero();
    }

    @Test
    void shouldRefuseACreationWithNoKey() throws Exception {
      // when
      var result = create(null, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
    }
  }

  @Nested
  class WhenThePairIsPaused {

    private static final String PAUSED_MESSAGE = "Creation of new Exchanges is paused for BTC to ETH; try again later";

    @BeforeEach
    @AfterEach
    void clearPauses() {
      jdbcTemplate.update("delete from exchange_creation_pause");
      jdbcTemplate.update("delete from exchange_operator_action");
    }

    @Test
    void shouldRefuseCreationAndAskNoOtherService() throws Exception {
      // given
      givenEveryCheckPasses();
      pauses.pause(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.CREATION_PAUSED, PAUSED_MESSAGE);
      assertThat(venueService.quoteQueries()).isZero();
      assertThat(custodyService.validations(VALIDATE_RECIPIENT)).isZero();
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldRefuseCreationWhileAllPairsArePaused() throws Exception {
      // given
      givenEveryCheckPasses();
      pauses.pause(CreationScope.ALL, ALICE_USER, SOME_REASON);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.CREATION_PAUSED, PAUSED_MESSAGE);
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldAnswerAReplayOfAnExchangeCreatedBeforeThePause() throws Exception {
      // given
      givenEveryCheckPasses();
      var created = responseReader.read(create(key, CREATE_EXCHANGE_REQUEST), ExchangeResponse.class);
      pauses.pause(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON);

      // when
      var replay = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertThat(replay.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(replay, ExchangeResponse.class)).isEqualTo(created);
    }

    @Test
    void shouldCreateOnRetryOnceThePairIsResumed() throws Exception {
      // given
      givenEveryCheckPasses();
      pauses.pause(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON);
      create(key, CREATE_EXCHANGE_REQUEST);
      pauses.resume(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON);

      // when
      var retry = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertThat(retry.getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
      assertThat(exchangesWithKey()).isEqualTo(1);
    }
  }

  @Nested
  class WhenACalledServiceFails {

    @BeforeEach
    void stubTheQuote() {
      venueService.stubQuote(BTC_ETH_QUOTE);
    }

    @Test
    void shouldAnswerUnavailableWhenCustodyServiceGivesNoAnswer() throws Exception {
      // given
      custodyService.stubValidationFault(VALIDATE_RECIPIENT);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldAnswerUnavailableWhenComplianceServiceFails() throws Exception {
      // given
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningFailureForAnyExchange(500);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldAnswerUnavailableWhenTheScreeningAnswerHasNoDecision() throws Exception {
      // given
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningWithoutADecisionForAnyExchange();

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldAnswerASanitisedErrorWhenTheScreeningDecidesAboutAnotherExchange() throws Exception {
      // given
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningAnswerForAnyExchange(new ScreeningDecisionResponse(OTHER_EXCHANGE_ID,
        Decision.PROCEED));

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
      assertNothingTakenOrRecorded();
    }

    @Test
    void shouldRefuseWhenNoDepositAddressIsFree() throws Exception {
      // given
      venueService.stubQuote(BTC_ETH_QUOTE);
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
        SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
      custodyService.stubPoolEmptyForAnyExchange(AssetCode.BTC);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY,
        "No Deposit Address for BTC is free right now; try again later");
      assertThat(exchangesWithKey()).isZero();
    }

    @Test
    void shouldAnswerASanitisedErrorWhenCustodyServiceRefusesTheAssignment() throws Exception {
      // given
      custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
        SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
      custodyService.stubAssignmentFailureForAnyExchange(AssetCode.BTC, 409);

      // when
      var result = create(key, CREATE_EXCHANGE_REQUEST);

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR, "Internal Server Error");
      assertThat(exchangesWithKey()).isZero();
    }
  }

  @Nested
  class ReadTests {

    @Test
    void shouldAnswerTheDepositOfAnExchangeInConfirming() throws Exception {
      // given
      var created = Exchange.createNew(uniqueNewExchange(), SOME_DEPOSIT_WINDOW, SOME_CLOCK).exchange();
      var confirming = depositSeen(created, seenDeposit(1), REQUIRED_CONFIRMATIONS).getLast()
        .exchange();
      exchanges.save(confirming);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, confirming.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(confirmingExchangeResponse(
        confirming.publicId(), confirming.depositDeadline(), SOME_TRANSACTION_HASH, 1));
    }

    @Test
    void shouldAnswerVerifyingWithItsReasonWhenScreeningHeldTheDeposit() throws Exception {
      // given
      var held = screened(uniqueScreeningExchange(), ScreeningDecision.HOLD).getLast().exchange();
      exchanges.save(held);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, held.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(verifyingExchangeResponse(
        held.publicId(), held.depositDeadline(), SOME_TRANSACTION_HASH));
    }

    @Test
    void shouldAnswerDelayedWhileTheExchangeWaitsForAnOperator() throws Exception {
      // given
      var failed = uniqueScreeningExchange().failScreening(SOME_SCREENING_CLOCK).exchange();
      exchanges.save(failed);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, failed.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(delayedExchangeResponse(
        failed.publicId(), failed.depositDeadline(), SOME_TRANSACTION_HASH));
    }

    @Test
    void shouldAnswerFinishedWithThePayout() throws Exception {
      // given
      var paid = paidOut(uniquePayingOutExchange(), COMPLETED_PAYOUT).getLast().exchange();
      exchanges.save(paid);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, paid.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(finishedExchangeResponse(
        paid.publicId(), paid.depositDeadline(), SOME_TRANSACTION_HASH, SOME_PAYOUT_HASH, "8.07430021"));
    }

    @Test
    void shouldAnswerRefundedWithTheReasonAndTheRefundsHash() throws Exception {
      // given
      var refunded = refunded(uniqueRefundingExchange(), COMPLETED_REFUND).getLast().exchange();
      exchanges.save(refunded);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, refunded.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        refunded.publicId(), refunded.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.REFUNDED,
        refundResponse(RefundState.REFUNDED, "0.4999", SOME_REFUND_HASH), false));
    }

    @Test
    void shouldAnswerFailedWithNothingToRefund() throws Exception {
      // given
      var unavailable = uniqueRefundUnavailableExchange();
      exchanges.save(unavailable);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, unavailable.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        unavailable.publicId(), unavailable.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.FAILED,
        refundResponse(RefundState.NOTHING_TO_REFUND), false));
    }

    @Test
    void shouldAnswerFailedWithTheAmountBeingRefunded() throws Exception {
      // given
      var refunding = uniqueRefundingExchange();
      exchanges.save(refunding);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, refunding.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        refunding.publicId(), refunding.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.FAILED,
        refundResponse(RefundState.REFUNDING, "0.4999", null), false));
    }

    @Test
    void shouldAnswerRefundPendingWithNoRefundAddress() throws Exception {
      // given
      var missing = uniqueRefundAddressMissingExchange();
      exchanges.save(missing);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, missing.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        missing.publicId(), missing.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING,
        refundResponse(RefundState.NO_REFUND_ADDRESS), false));
    }

    @Test
    void shouldAnswerRefundPendingWhileTheRefundAddressIsScreened() throws Exception {
      // given
      var screening = exchanges.save(uniqueRefundScreeningExchange());

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, screening.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        screening.publicId(), screening.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING,
        refundResponse(RefundState.REFUNDING), false));
    }

    @Test
    void shouldAnswerDelayedWhileAStoppedRefundScreeningWaitsForAnOperator() throws Exception {
      // given
      var stopped = exchanges.save(uniqueRefundScreeningStoppedExchange());

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, stopped.publicId())).andReturn();

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        stopped.publicId(), stopped.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING,
        refundResponse(RefundState.REFUNDING), true));
    }

    @Test
    void shouldLeaveTheRefundOutWhenNoneIsDue() throws Exception {
      // given
      var sending = uniquePayingOutExchange();
      exchanges.save(sending);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, sending.publicId())).andReturn();

      // then
      assertThat(result.getResponse().getContentAsString()).doesNotContain("refund").doesNotContain("failedReason");
    }

    @Test
    void shouldLeaveThePayoutOutWhileSending() throws Exception {
      // given
      var sending = uniquePayingOutExchange();
      exchanges.save(sending);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, sending.publicId())).andReturn();

      // then
      assertThat(result.getResponse().getContentAsString()).contains("\"SENDING\"").doesNotContain("payout");
    }

    @Test
    void shouldLeaveTheVerifyingReasonOutOutsideVerifying() throws Exception {
      // given
      var screening = uniqueScreeningExchange();
      exchanges.save(screening);

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, screening.publicId())).andReturn();

      // then
      assertThat(result.getResponse().getContentAsString()).doesNotContain("verifyingReason");
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchangeId() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = mockMvc.perform(get(GuestRoutes.EXCHANGE, unknown)).andReturn();

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID %s".formatted(unknown));
    }

    @Test
    void shouldRefuseAnExchangeIdThatIsNotAUuid() throws Exception {
      // when
      var result = mockMvc.perform(get("/v1/guest/exchanges/abc")).andReturn();

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Parameter exchangeId has an invalid value");
    }
  }

  @Nested
  class RefundAddressTests {

    private static final String WRONG_SECRET = "x".repeat(43);

    @Test
    void shouldTakeTheRefundAddressAndAnswerTheRefundUnderWay() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      var result = giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        pending.publicId(), pending.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING,
        refundResponse(RefundState.REFUNDING), false));
    }

    @Test
    void shouldPutTheAddressOnFileForALaterDepositOfAnExpiredExchange() throws Exception {
      // given
      var waiting = exchanges.save(withWaitingCooldownDeposit(
        exchanges.save(uniqueExpiredCoolingExchangeWithoutRefundAddress())));
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      giveRefundAddress(waiting.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(exchanges.findByPublicId(waiting.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version")
        .isEqualTo(waiting.giveRefundAddress(SOME_REFUND_ADDRESS, IdempotencyKey.parse(key)).exchange());
    }

    @Test
    void shouldHoldTheAddressForALaterDepositMovedToTheHoldingWallet() throws Exception {
      // given
      var moved = exchanges.save(withMovedCooldownDeposit(
        exchanges.save(uniqueExpiredCoolingExchangeWithoutRefundAddress())));
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      giveRefundAddress(moved.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      var expected = moved.giveRefundAddress(SOME_REFUND_ADDRESS, IdempotencyKey.parse(key)).exchange();
      assertThat(expected.heldRefundAddress()).isEqualTo(SOME_REFUND_ADDRESS);
      assertThat(exchanges.findByPublicId(moved.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version")
        .isEqualTo(expected);
    }

    @Test
    void shouldRefuseTheAddressWhenOnlyAFailedMoveWaits() throws Exception {
      // given
      var failed = exchanges.save(withMoveFailedCooldownDeposit(
        exchanges.save(uniqueExpiredCoolingExchangeWithoutRefundAddress())));
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      var result = giveRefundAddress(failed.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.REFUND_ADDRESS_NOT_WANTED,
        "Exchange %s wants no Refund Address".formatted(failed.publicId()));
      assertThat(exchanges.findByPublicId(failed.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version")
        .isEqualTo(failed);
    }

    @Test
    void shouldRecordTheRefundAddressAndItsKey() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version")
        .isEqualTo(pending.giveRefundAddress(SOME_REFUND_ADDRESS, IdempotencyKey.parse(key)).exchange());
    }

    @Test
    void shouldHoldTheAddressForAnOperatorWhileAReturnFromTheVenueWaitsForOne() throws Exception {
      // given
      var missing = uniqueReturnAddressMissingExchange();
      exchanges.save(missing);
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      var result = giveRefundAddress(missing.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ExchangeResponse.class).refund())
        .isEqualTo(refundResponse(RefundState.ADDRESS_HELD));
      assertThat(exchanges.findByPublicId(missing.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version")
        .isEqualTo(missing.giveRefundAddress(SOME_REFUND_ADDRESS, IdempotencyKey.parse(key)).exchange());
    }

    @Test
    void shouldHoldAnAddressGivenAfterTheMoveToTheHoldingWalletForAnOperator() throws Exception {
      // given
      var posted = uniqueHoldingPostedExchange();
      exchanges.save(posted);
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      var result = giveRefundAddress(posted.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ExchangeResponse.class).refund())
        .isEqualTo(refundResponse(RefundState.ADDRESS_HELD));
      assertThat(exchanges.findByPublicId(posted.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version")
        .isEqualTo(posted.giveRefundAddress(SOME_REFUND_ADDRESS, IdempotencyKey.parse(key)).exchange());
    }

    @Test
    void shouldAnswerTheHeldAddressGivenAgainAsHeldAndChangeNothing() throws Exception {
      // given
      var posted = uniqueHoldingPostedExchange();
      exchanges.save(posted);
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      giveRefundAddress(posted.publicId(), key, REFUND_ADDRESS_REQUEST);
      var held = exchanges.findByPublicId(posted.publicId()).orElseThrow();

      // when
      var result = giveRefundAddress(posted.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(responseReader.read(result, ExchangeResponse.class).refund())
        .isEqualTo(refundResponse(RefundState.ADDRESS_HELD));
      assertThat(exchanges.findByPublicId(posted.publicId())).get().usingRecursiveComparison().isEqualTo(held);
    }

    @Test
    void shouldRefuseAnotherAddressWhileOneIsHeldAfterTheMove() throws Exception {
      // given
      var posted = uniqueHoldingPostedExchange();
      exchanges.save(posted);
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      giveRefundAddress(posted.publicId(), key, REFUND_ADDRESS_REQUEST);
      var held = exchanges.findByPublicId(posted.publicId()).orElseThrow();

      // when
      var result = giveRefundAddress(posted.publicId(), UUID.randomUUID().toString(),
        REFUND_ADDRESS_REQUEST.toBuilder().refundAddress(OTHER_REFUND_ADDRESS).build());

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.REFUND_ADDRESS_NOT_WANTED,
        "Exchange %s wants no Refund Address".formatted(posted.publicId()));
      assertThat(exchanges.findByPublicId(posted.publicId())).get().usingRecursiveComparison().isEqualTo(held);
    }

    @Test
    void shouldAnswerTheSameAddressUnderTheSameKeyForAHeldReturnAsHeldAndChangeNothing() throws Exception {
      // given
      var missing = uniqueReturnAddressMissingExchange();
      exchanges.save(missing);
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      giveRefundAddress(missing.publicId(), key, REFUND_ADDRESS_REQUEST);
      var held = exchanges.findByPublicId(missing.publicId()).orElseThrow();

      // when
      var result = giveRefundAddress(missing.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ExchangeResponse.class).refund())
        .isEqualTo(refundResponse(RefundState.ADDRESS_HELD));
      assertThat(exchanges.findByPublicId(missing.publicId())).get().usingRecursiveComparison().isEqualTo(held);
    }

    @Test
    void shouldAnswerARetryWithTheSameKeyAsTheFirstAndAskNoOneAgain() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      var first = responseReader.read(giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST),
        ExchangeResponse.class);

      // when
      var retry = giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(retry.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(retry, ExchangeResponse.class)).isEqualTo(first);
      assertThat(custodyService.validations(VALIDATE_REFUND)).isEqualTo(1);
    }

    @Test
    void shouldRefuseTheSameKeyWithAnotherAddressAndChangeNothing() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);
      var given = exchanges.findByPublicId(pending.publicId()).orElseThrow();

      // when
      var result = giveRefundAddress(pending.publicId(), key,
        refundAddressRequestBuilder().refundAddress(OTHER_REFUND_ADDRESS).build());

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key %s was already used for a different request".formatted(key));
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison().isEqualTo(given);
    }

    @Test
    void shouldRefuseARefundAddressWithNoKeyAndAskNoOne() throws Exception {
      // given
      var pending = savedRefundPendingExchange();

      // when
      var result = giveRefundAddress(pending.publicId(), null, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
      assertThat(custodyService.validations()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "c232ab00-9414-11ec-b3c8-9f6bdeced846"})
    void shouldRefuseAKeyThatIsNotARandomUuid(String badKey) throws Exception {
      // given
      var pending = savedRefundPendingExchange();

      // when
      var result = giveRefundAddress(pending.publicId(), badKey, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be a random (version 4) UUID");
      assertThat(custodyService.validations()).isZero();
    }

    @Test
    void shouldNeverAnswerTheSecretItsHashOrTheAddress() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      var result = giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertThat(result.getResponse().getContentAsString())
        .doesNotContain(SOME_ACTION_SECRET)
        .doesNotContain(Sha256.hex(SOME_ACTION_SECRET))
        .doesNotContain(SOME_REFUND_ADDRESS);
    }

    @ParameterizedTest
    @ArgumentsSource(InvalidRefundAddressRequestProvider.class)
    void shouldRefuseAMalformedRequestNamingTheFieldAndAskingNoOne(RefundAddressRequest request,
      Map<String, List<String>> errors) throws Exception {
      // given
      var pending = savedRefundPendingExchange();

      // when
      var result = giveRefundAddress(pending.publicId(), key, request);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertThat(custodyService.validations()).isZero();
    }

    @Test
    void shouldRefuseAnAddressCustodyServiceJudgesNotValidAndRecordNothing() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, SOME_REFUND_ADDRESS, false,
        AddressRefusalReason.NOT_VALID_ON_NETWORK, "Bad checksum"));

      // when
      var result = giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REFUND_ADDRESS,
        "The Refund Address is not a valid BTC address: it fails the Bitcoin network's check, which is often a "
          + "typing mistake");
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(pending);
    }

    @Test
    void shouldTakeTheRefundAddressGivenWithAnActionTokenOfTheExchange() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      var token = tokenFor(pending.id(), ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE);
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      var result = giveRefundAddress(pending.publicId(), key,
        refundAddressRequestBuilder().actionSecret(token.value()).build());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(refundExchangeResponse(
        pending.publicId(), pending.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING,
        refundResponse(RefundState.REFUNDING), false));
    }

    @Test
    void shouldRefuseARefundAddressWithAnActionTokenPastItsLifetime() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      var token = tokenFor(pending.id(), ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE,
        Instant.now().minus(Duration.ofDays(7)).minusSeconds(60));

      // when
      var result = giveRefundAddress(pending.publicId(), key,
        refundAddressRequestBuilder().actionSecret(token.value()).build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(pending.publicId()));
      assertThat(custodyService.validations()).isZero();
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(pending);
    }

    @Test
    void shouldTakeTheRefundAddressGivenWithTheActionSecretWhenEveryTokenHasExpired() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      tokenFor(pending.id(), ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE,
        Instant.now().minus(Duration.ofDays(30)));
      custodyService.stubValidation(valid(VALIDATE_REFUND));

      // when
      var result = giveRefundAddress(pending.publicId(), key,
        refundAddressRequestBuilder().actionSecret(SOME_ACTION_SECRET).build());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Test
    void shouldRefuseAnActionTokenOfAnotherExchange() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      var other = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
      var token = tokenFor(other.id(), ActionTokenPurpose.REFUND_ADDRESS_NEEDED_NOTICE);

      // when
      var result = giveRefundAddress(pending.publicId(), key,
        refundAddressRequestBuilder().actionSecret(token.value()).build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(pending.publicId()));
      assertThat(custodyService.validations()).isZero();
    }

    @Test
    void shouldRefuseAWrongSecretAskingNoOneAndRecordingNothing() throws Exception {
      // given
      var pending = savedRefundPendingExchange();

      // when
      var result = giveRefundAddress(pending.publicId(), key,
        refundAddressRequestBuilder().actionSecret(WRONG_SECRET).build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(pending.publicId()));
      assertThat(custodyService.validations()).isZero();
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(pending);
    }

    @Test
    void shouldRefuseAWrongSecretTheSameWayForAnExchangeThatWantsNoAddress() throws Exception {
      // given
      var refunding = uniqueRefundingExchange();
      exchanges.save(refunding);

      // when
      var result = giveRefundAddress(refunding.publicId(), key,
        refundAddressRequestBuilder().actionSecret(WRONG_SECRET).build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(refunding.publicId()));
    }

    @Test
    void shouldRefuseAnAddressForAnExchangeThatAlreadyHasOne() throws Exception {
      // given
      var given = uniqueRefundAddressMissingExchange().giveRefundAddress(SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY)
        .exchange();
      exchanges.save(given);

      // when
      var result = giveRefundAddress(given.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.REFUND_ADDRESS_NOT_WANTED,
        "Exchange %s wants no Refund Address".formatted(given.publicId()));
      assertThat(custodyService.validations()).isZero();
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchangeId() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = giveRefundAddress(unknown, key, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID %s".formatted(unknown));
    }

    @ParameterizedTest
    @EnumSource(value = Decision.class, names = {"HOLD", "REFUSE"})
    void shouldRefuseAnAddressScreeningDoesNotClearAndRecordNothing(Decision decision) throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC,
        SOME_REFUND_ADDRESS, decision);

      // when
      var result = giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.REFUND_ADDRESS_REFUSED,
        "The Refund Address cannot be used for an Exchange; give another address or contact support");
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(pending);
    }

    @Test
    void shouldAnswerUnavailableAndRecordNothingWhenComplianceServiceFails() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidation(valid(VALIDATE_REFUND));
      complianceService.stubScreeningFailureForAnyExchange(503);

      // when
      var result = giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(pending);
    }

    @Test
    void shouldAnswerUnavailableAndRecordNothingWhenCustodyServiceGivesNoAnswer() throws Exception {
      // given
      var pending = savedRefundPendingExchange();
      custodyService.stubValidationFault(VALIDATE_REFUND);

      // when
      var result = giveRefundAddress(pending.publicId(), key, REFUND_ADDRESS_REQUEST);

      // then
      assertApiError(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE, "Service Unavailable");
      assertThat(exchanges.findByPublicId(pending.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(pending);
    }

    private Exchange savedRefundPendingExchange() {
      var pending = uniqueRefundAddressMissingExchange();
      exchanges.save(pending);
      return pending;
    }

    private MvcResult giveRefundAddress(UUID exchangeId, @Nullable String idempotencyKey,
      RefundAddressRequest request) throws Exception {
      var builder = post(GuestRoutes.REFUND_ADDRESS, exchangeId).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(request));
      if (idempotencyKey != null) {
        builder.header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, idempotencyKey);
      }
      return mockMvc.perform(builder).andReturn();
    }
  }

  @Nested
  class ApprovalTests {

    private static final String WRONG_SECRET = "x".repeat(43);
    private static final Clock NOW_IN_MICROS = Clock.tick(Clock.systemUTC(), Duration.of(1, ChronoUnit.MICROS));

    @ParameterizedTest
    @CsvSource({"APPROVE, APPROVED", "DECLINE, DECLINED"})
    void shouldTakeTheAnswerAndAnswerTheExchangeWithIt(ApprovalDecision decision, ApprovalAnswer answer)
      throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();

      // when
      var result = answerApproval(awaiting.publicId(), key, approvalRequestBuilder().answer(decision).build());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(awaitingApprovalExchangeResponse(
        awaiting.publicId(), awaiting.depositDeadline(), SOME_TRANSACTION_HASH, deadlineOf(awaiting), answer));
    }

    @Test
    void shouldTakeAnAnswerGivenWithAnActionTokenOfTheExchange() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();
      var token = tokenFor(awaiting.id(), ActionTokenPurpose.APPROVAL_NEEDED_NOTICE);

      // when
      var result = answerApproval(awaiting.publicId(), key, approvalRequestBuilder()
        .answer(ApprovalDecision.APPROVE).actionSecret(token.value()).build());

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, ExchangeResponse.class)).isEqualTo(awaitingApprovalExchangeResponse(
        awaiting.publicId(), awaiting.depositDeadline(), SOME_TRANSACTION_HASH, deadlineOf(awaiting),
        ApprovalAnswer.APPROVED));
    }

    @Test
    void shouldRefuseAnAnswerWithAnActionTokenPastItsLifetime() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();
      var token = tokenFor(awaiting.id(), ActionTokenPurpose.APPROVAL_NEEDED_NOTICE,
        Instant.now().minus(Duration.ofDays(7)).minusSeconds(60));

      // when
      var result = answerApproval(awaiting.publicId(), key, approvalRequestBuilder().actionSecret(token.value())
        .build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(awaiting.publicId()));
      assertThat(exchanges.findByPublicId(awaiting.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(awaiting);
    }

    @Test
    void shouldRefuseAnAnswerWithAnActionTokenOfAnotherExchange() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();
      var other = exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));
      var token = tokenFor(other.id(), ActionTokenPurpose.APPROVAL_NEEDED_NOTICE);

      // when
      var result = answerApproval(awaiting.publicId(), key, approvalRequestBuilder().actionSecret(token.value())
        .build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(awaiting.publicId()));
    }

    @Test
    void shouldRecordTheAnswerAndItsKey() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();

      // when
      answerApproval(awaiting.publicId(), key, APPROVAL_REQUEST);

      // then
      assertThat(exchanges.findByPublicId(awaiting.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version", "approval.answeredAt")
        .isEqualTo(awaiting.answerApproval(com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer.APPROVED,
          IdempotencyKey.parse(key), Clock.systemUTC()).exchange());
    }

    @Test
    void shouldAnswerARetryWithTheSameKeyAsTheFirst() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();
      var first = responseReader.read(answerApproval(awaiting.publicId(), key, APPROVAL_REQUEST),
        ExchangeResponse.class);

      // when
      var retry = answerApproval(awaiting.publicId(), key, APPROVAL_REQUEST);

      // then
      assertThat(retry.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(retry, ExchangeResponse.class)).isEqualTo(first);
    }

    @Test
    void shouldRefuseTheSameKeyWithTheOtherAnswerAndChangeNothing() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();
      answerApproval(awaiting.publicId(), key, APPROVAL_REQUEST);
      var answered = exchanges.findByPublicId(awaiting.publicId()).orElseThrow();

      // when
      var result = answerApproval(awaiting.publicId(), key,
        approvalRequestBuilder().answer(ApprovalDecision.DECLINE).build());

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key %s was already used for a different request".formatted(key));
      assertThat(exchanges.findByPublicId(awaiting.publicId())).get().usingRecursiveComparison().isEqualTo(answered);
    }

    @Test
    void shouldRefuseAnAnswerWithNoKey() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();

      // when
      var result = answerApproval(awaiting.publicId(), null, APPROVAL_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
      assertUnchanged(awaiting);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "c232ab00-9414-11ec-b3c8-9f6bdeced846"})
    void shouldRefuseAKeyThatIsNotARandomUuid(String badKey) throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();

      // when
      var result = answerApproval(awaiting.publicId(), badKey, APPROVAL_REQUEST);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be a random (version 4) UUID");
      assertUnchanged(awaiting);
    }

    @ParameterizedTest
    @ArgumentsSource(InvalidApprovalRequestProvider.class)
    void shouldRefuseAMalformedRequestNamingTheField(ApprovalRequest request, Map<String, List<String>> errors)
      throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();

      // when
      var result = answerApproval(awaiting.publicId(), key, request);

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertUnchanged(awaiting);
    }

    @Test
    void shouldRefuseAnAnswerThatIsNeitherApproveNorDecline() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();
      var body = "{\"answer\":\"MAYBE\",\"actionSecret\":\"%s\"}".formatted(SOME_ACTION_SECRET);

      // when
      var result = mockMvc.perform(post(GuestRoutes.APPROVAL, awaiting.publicId())
        .contentType(MediaType.APPLICATION_JSON).header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, key).content(body))
        .andReturn();

      // then
      assertThat(new StatusAndCode(result.getResponse().getStatus(),
        responseReader.read(result, ApiError.class).code()))
        .isEqualTo(new StatusAndCode(HttpStatus.BAD_REQUEST.value(), ErrorCodes.INVALID_REQUEST));
      assertUnchanged(awaiting);
    }

    @Test
    void shouldRefuseAnAnswerForAnExchangeThatWaitsForNone() throws Exception {
      // given
      var sweeping = uniqueSweepingExchange();
      exchanges.save(sweeping);

      // when
      var result = answerApproval(sweeping.publicId(), key, APPROVAL_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.APPROVAL_NOT_WANTED,
        "Exchange %s waits for no answer to a new Estimate".formatted(sweeping.publicId()));
      assertUnchanged(sweeping);
    }

    @Test
    void shouldRefuseASecondAnswerWithAnotherKey() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();
      answerApproval(awaiting.publicId(), UUID.randomUUID().toString(), APPROVAL_REQUEST);
      var answered = exchanges.findByPublicId(awaiting.publicId()).orElseThrow();

      // when
      var result = answerApproval(awaiting.publicId(), key,
        approvalRequestBuilder().answer(ApprovalDecision.DECLINE).build());

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.APPROVAL_NOT_WANTED,
        "Exchange %s waits for no answer to a new Estimate".formatted(awaiting.publicId()));
      assertThat(exchanges.findByPublicId(awaiting.publicId())).get().usingRecursiveComparison().isEqualTo(answered);
    }

    @Test
    void shouldRefuseAnAnswerOnceTheDeadlineHasPassed() throws Exception {
      // given
      var lapsed = uniqueAwaitingApprovalExchange(Clock.offset(NOW_IN_MICROS, Duration.ofHours(-25)));
      exchanges.save(lapsed);

      // when
      var result = answerApproval(lapsed.publicId(), key, APPROVAL_REQUEST);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.APPROVAL_NOT_WANTED,
        "Exchange %s waits for no answer to a new Estimate".formatted(lapsed.publicId()));
      assertUnchanged(lapsed);
    }

    @Test
    void shouldRefuseAWrongSecretAndRecordNothing() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();

      // when
      var result = answerApproval(awaiting.publicId(), key,
        approvalRequestBuilder().actionSecret(WRONG_SECRET).build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(awaiting.publicId()));
      assertUnchanged(awaiting);
    }

    @Test
    void shouldRefuseAWrongSecretTheSameWayForAnExchangeThatWaitsForNoAnswer() throws Exception {
      // given
      var sweeping = uniqueSweepingExchange();
      exchanges.save(sweeping);

      // when
      var result = answerApproval(sweeping.publicId(), key,
        approvalRequestBuilder().actionSecret(WRONG_SECRET).build());

      // then
      assertApiError(result, HttpStatus.FORBIDDEN, ErrorCodes.ACTION_SECRET_REFUSED,
        "The action secret does not allow acting on Exchange %s".formatted(sweeping.publicId()));
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownExchangeId() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = answerApproval(unknown, key, APPROVAL_REQUEST);

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.EXCHANGE_NOT_FOUND,
        "No Exchange has the Exchange ID %s".formatted(unknown));
    }

    @Test
    void shouldNeverAnswerTheSecretOrItsHash() throws Exception {
      // given
      var awaiting = savedAwaitingApprovalExchange();

      // when
      var result = answerApproval(awaiting.publicId(), key, APPROVAL_REQUEST);

      // then
      assertThat(result.getResponse().getContentAsString())
        .doesNotContain(SOME_ACTION_SECRET)
        .doesNotContain(Sha256.hex(SOME_ACTION_SECRET));
    }

    private Exchange savedAwaitingApprovalExchange() {
      var awaiting = uniqueAwaitingApprovalExchange(NOW_IN_MICROS);
      exchanges.save(awaiting);
      return awaiting;
    }

    private Instant deadlineOf(Exchange exchange) {
      return Objects.requireNonNull(exchange.approval()).deadline();
    }

    private void assertUnchanged(Exchange exchange) {
      assertThat(exchanges.findByPublicId(exchange.publicId())).get().usingRecursiveComparison()
        .ignoringFields("version").isEqualTo(exchange);
    }

    private MvcResult answerApproval(UUID exchangeId, @Nullable String idempotencyKey, ApprovalRequest request)
      throws Exception {
      var builder = post(GuestRoutes.APPROVAL, exchangeId).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(request));
      if (idempotencyKey != null) {
        builder.header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, idempotencyKey);
      }
      return mockMvc.perform(builder).andReturn();
    }

    private record StatusAndCode(int status, String code) {
    }
  }

  private void givenEveryCheckPasses() {
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
    custodyService.stubValidation(valid(VALIDATE_REFUND));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
      SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
    custodyService.stubAssignmentForAnyExchange(AssetCode.BTC, SOME_DEPOSIT_ADDRESS);
  }

  private MvcResult create(@Nullable String idempotencyKey, CreateExchangeRequest request) throws Exception {
    return create(idempotencyKey, clientIp, request, Map.of());
  }

  private MvcResult create(@Nullable String idempotencyKey, @Nullable String clientIpHeader,
    CreateExchangeRequest request, Map<String, String> headers) throws Exception {
    var builder = post(GuestRoutes.EXCHANGES).contentType(MediaType.APPLICATION_JSON)
      .content(objectMapper.writeValueAsString(request));
    if (idempotencyKey != null) {
      builder.header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, idempotencyKey);
    }
    if (clientIpHeader != null) {
      builder.header(GuestRoutes.CLIENT_IP_HEADER, clientIpHeader);
    }
    headers.forEach(builder::header);
    var result = mockMvc.perform(builder).andReturn();
    return result.getRequest().isAsyncStarted() ? mockMvc.perform(asyncDispatch(result)).andReturn() : result;
  }

  private void assertNothingTakenOrRecorded() {
    assertThat(custodyService.assignedExchangeIds()).isEmpty();
    assertThat(exchangesWithKey()).isZero();
  }

  private String ipKeyOf(String address) {
    return SOME_IP_KEY_HASHER.keyOf(ClientAddress.parse(address)).value();
  }

  private int attemptsOf(String address) {
    var count = jdbcTemplate.queryForObject("select count(*) from exchange_creation_attempt where ip_key = ?",
      Integer.class, ipKeyOf(address));
    return count == null ? 0 : count;
  }

  private int creationRequestsWithKey() {
    var count = jdbcTemplate.queryForObject("select count(*) from exchange_creation_request where idempotency_key = ?",
      Integer.class, key);
    return count == null ? 0 : count;
  }

  private int exchangesWithKey() {
    var count = jdbcTemplate.queryForObject("select count(*) from exchange where idempotency_key = ?",
      Integer.class, key);
    return count == null ? 0 : count;
  }

  private ActionToken tokenFor(UUID exchangeId, ActionTokenPurpose purpose) {
    return tokenFor(exchangeId, purpose, Instant.now());
  }

  private ActionToken tokenFor(UUID exchangeId, ActionTokenPurpose purpose, Instant issuedAt) {
    var token = tokenGenerator.next();
    tokens.save(new IssuedActionToken(exchangeId, token.hash(), purpose, issuedAt));
    return token;
  }
}
