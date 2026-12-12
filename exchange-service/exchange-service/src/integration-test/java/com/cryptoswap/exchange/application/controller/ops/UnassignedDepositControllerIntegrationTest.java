package com.cryptoswap.exchange.application.controller.ops;

import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.custodyApiError;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FEE_PAID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFeePostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.unassignedSeenDeposit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.DepositReturnResponse;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RetryUnassignedPostingRequest;
import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.api.model.UnassignedDepositResponse;
import com.cryptoswap.exchange.api.model.UnassignedDepositStatus;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositRepository;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.exchange.test.fixtures.InvalidRetryUnassignedPostingRequestProvider;
import com.cryptoswap.exchange.test.fixtures.InvalidReturnUnassignedDepositRequestProvider;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class UnassignedDepositControllerIntegrationTest extends RestControllerAbstractTest {

  private static final Duration RELAYED_WITHIN = Duration.ofSeconds(20);
  private static final Duration NOTHING_WITHIN = Duration.ofSeconds(3);
  private static final String BTC_DEPOSIT_ADDRESS = "bc1qunassigned0controller0test0address0q8x7k2";
  private static final String ETH_DEPOSIT_ADDRESS = "0x1111111111111111111111111111111111111111";
  private static final String BTC_RETURN_ADDRESS = "bc1qsender0controller0test0return0z7y6x5w4v3";
  private static final String ETH_RETURN_ADDRESS = "0x2222222222222222222222222222222222222222";
  private static final String SOME_REASON = "Sender asked for it back";
  private static final CryptoAmount BTC_DEPOSIT = new CryptoAmount(new BigDecimal("0.01"), Asset.BTC);
  private static final CryptoAmount USDT_DEPOSIT = new CryptoAmount(new BigDecimal("100"), Asset.USDT);
  private static final CryptoAmount ETH_DEPOSIT = new CryptoAmount(new BigDecimal("0.5"), Asset.ETH);
  private static final BigDecimal BTC_FEE = new BigDecimal("0.00005");

  private record PageMetadata(long size, long number, long totalElements, long totalPages) {
  }

  private record ReadPage(List<UnassignedDepositResponse> content, PageMetadata page) {
  }

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private final JdbcTemplate jdbcTemplate;
  private final UnassignedDepositRepository deposits;
  private final String kafkaBrokers;
  private final String transferTopic;
  private final String postingTopic;

  @Autowired
  UnassignedDepositControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc, JdbcTemplate jdbcTemplate,
    UnassignedDepositRepository deposits, Environment environment, EventRouting routing) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.deposits = deposits;
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.transferTopic = routing.outputFor(RequestTransferCommand.class).destination();
    this.postingTopic = routing.outputFor(PostingRequestedEvent.class).destination();
  }

  @BeforeEach
  @AfterEach
  void clearDepositsAndActions() {
    jdbcTemplate.update("delete from exchange_unassigned_deposit");
    jdbcTemplate.update("delete from exchange_operator_action");
  }

  @Nested
  class WhenListing {

    @Test
    void shouldListTheNewestFirstEachByItsTransferId() throws Exception {
      // given
      var older = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      var newer = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, ETH_DEPOSIT));

      // when
      var page = list("?page=0&size=20");

      // then
      assertThat(page.content()).extracting(UnassignedDepositResponse::transferId)
        .containsExactly(newer.transferId(), older.transferId());
      assertThat(page.page()).isEqualTo(new PageMetadata(20, 0, 2, 1));
      assertThat(page.content().getLast()).usingRecursiveComparison()
        .isEqualTo(new UnassignedDepositResponse(older.publicId(), older.transferId(), BTC_DEPOSIT_ADDRESS,
          older.transactionHash(), new CryptoAmountResponse("0.01", com.cryptoswap.exchange.api.model.Asset.BTC), 1,
          1, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED, SOME_DEPOSIT_CLOCK.instant(), null,
          SOME_DEPOSIT_CLOCK.instant(), null));
    }

    @Test
    void shouldShowAReturnedDepositWithItsHash() throws Exception {
      // given
      var returned = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT)
        .returnRequested(new ReturnOrder("op-1", BTC_RETURN_ADDRESS, SOME_REASON, ALICE_USER),
          new CryptoAmount(BTC_FEE, Asset.BTC), SOME_ACTION_CLOCK)
        .unassignedDeposit()
        .returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit()
        .returnPostingTriggered(SOME_DEPOSIT_CLOCK).unassignedDeposit());

      // when
      var page = list("");

      // then
      assertThat(page.content()).singleElement().satisfies(entry -> {
        assertThat(entry.id()).isEqualTo(returned.publicId());
        assertThat(entry.status()).isEqualTo(UnassignedDepositStatus.RETURN_POSTING_TRIGGERED);
        assertThat(entry.depositReturn()).isEqualTo(new DepositReturnResponse(1, BTC_RETURN_ADDRESS, SOME_REASON,
          ALICE, btc("0.00995"), btc("0.00005"), RETURN_HASH, btc("0.00004"), null));
      });
    }

    @Test
    void shouldAnswerAPage() throws Exception {
      // given
      var oldest = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));

      // when
      var page = list("?size=2&page=1");

      // then
      assertThat(page.content()).extracting(UnassignedDepositResponse::id).containsExactly(oldest.publicId());
      assertThat(page.page()).isEqualTo(new PageMetadata(2, 1, 3, 2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"size=0", "size=101", "page=-1", "page=21474837"})
    void shouldRefuseAPageOutOfBounds(String query) throws Exception {
      // when
      var result = mockMvc.perform(get(OpsRoutes.UNASSIGNED_DEPOSITS + "?" + query)
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))).andReturn();

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST);
    }

    @Test
    void shouldRefuseTheListWithoutAKey() throws Exception {
      // when
      var result = mockMvc.perform(get(OpsRoutes.UNASSIGNED_DEPOSITS)).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
    }
  }

  @Nested
  class WhenReturning {

    @Test
    void shouldReturnATokenDepositWholeAndRecordTheAction() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, USDT_DEPOSIT));
      validAddress(AssetCode.USDT_ERC20, ETH_RETURN_ADDRESS);

      // when
      var result = sendReturn(deposit, "op-usdt-1", ETH_RETURN_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      var answered = responseReader.read(result, UnassignedDepositResponse.class);
      assertThat(answered.status()).isEqualTo(UnassignedDepositStatus.RETURN_TRIGGERED);
      assertThat(answered.depositReturn()).isEqualTo(new DepositReturnResponse(1, ETH_RETURN_ADDRESS, SOME_REASON,
        ALICE, new CryptoAmountResponse("100", com.cryptoswap.exchange.api.model.Asset.USDT),
        new CryptoAmountResponse("0", com.cryptoswap.exchange.api.model.Asset.USDT), null, null, null));
      assertThat(transferRequests(deposit, 1)).singleElement().usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(new RequestTransferCommand(deposit.key() + ":RETURN_TRIGGERED:1", TransferPurpose.RETURN_DEPOSIT,
          null, AssetCode.USDT_ERC20, new BigDecimal("100"), ETH_RETURN_ADDRESS, deposit.transferId(),
          ETH_DEPOSIT_ADDRESS));
      assertThat(custodyService.networkFeeEstimates()).isZero();
      assertThat(actionsOn(deposit)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETURN_UNASSIGNED_DEPOSIT,
          SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString(), SOME_REASON, Instant.EPOCH));
    }

    @Test
    void shouldReturnBitcoinLessTheFeeEstimate() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      validAddress(AssetCode.BTC, BTC_RETURN_ADDRESS);
      custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, BTC_FEE));

      // when
      var result = sendReturn(deposit, "op-btc-1", BTC_RETURN_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(transferRequests(deposit, 1)).singleElement()
        .satisfies(request -> assertThat(request.amount()).isEqualByComparingTo("0.00995"));
    }

    @Test
    void shouldReturnAgainAfterAFailureUnderTheNextAttempt() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT)
        .returnRequested(new ReturnOrder("op-first", BTC_RETURN_ADDRESS, SOME_REASON, ALICE_USER),
          new CryptoAmount(BTC_FEE, Asset.BTC), SOME_ACTION_CLOCK)
        .unassignedDeposit()
        .returnFailed(null, "The custody vendor reports the send as failed", null, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit());
      validAddress(AssetCode.BTC, BTC_RETURN_ADDRESS);
      custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, BTC_FEE));

      // when
      var result = sendReturn(deposit, "op-second", BTC_RETURN_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(transferRequests(deposit, 1)).extracting(RequestTransferCommand::idempotencyReference)
        .containsExactly(deposit.key() + ":RETURN_TRIGGERED:2");
    }

    @Test
    void shouldRefuseADepositNoLargerThanItsFee() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, new CryptoAmount(BTC_FEE, Asset.BTC)));
      validAddress(AssetCode.BTC, BTC_RETURN_ADDRESS);
      custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, BTC_FEE));

      // when
      var result = sendReturn(deposit, "op-small", BTC_RETURN_ADDRESS);

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.DEPOSIT_BELOW_NETWORK_FEE);
      assertUnchanged(deposit);
    }

    @ParameterizedTest
    @EnumSource(value = Decision.class, names = {"HOLD", "REFUSE"})
    void shouldRefuseADestinationScreeningDoesNotClearAndRecordTheRefusal(Decision decision) throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      validAddress(AssetCode.BTC, BTC_RETURN_ADDRESS, decision);

      // when
      var result = sendReturn(deposit, "op-screened", BTC_RETURN_ADDRESS);

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.RETURN_DESTINATION_REFUSED);
      var stored = deposits.findByPublicId(deposit.publicId()).orElseThrow();
      assertThat(stored.getCurrentState()).isEqualTo(deposit.getCurrentState());
      assertThat(custodyService.networkFeeEstimates()).isZero();
      assertThat(actionsOn(deposit)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETURN_DESTINATION_REFUSED,
          SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString(), SOME_REASON, Instant.EPOCH));
    }

    @Test
    void shouldAnswerUnavailableAndRecordNothingWhenComplianceServiceFails() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, BTC_RETURN_ADDRESS, true, null,
        null));
      complianceService.stubScreeningFailureForAnyExchange(503);

      // when
      var result = sendReturn(deposit, "op-unscreened", BTC_RETURN_ADDRESS);

      // then
      assertRefused(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE);
      assertUnchanged(deposit);
    }

    @Test
    void shouldRefuseAnAddressNotValidForTheAsset() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, ETH_DEPOSIT));
      custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, BTC_RETURN_ADDRESS, false,
        AddressRefusalReason.WRONG_FORMAT, "Not an Ethereum address"));

      // when
      var result = sendReturn(deposit, "op-bad-address", BTC_RETURN_ADDRESS);

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_RETURN_ADDRESS);
      assertUnchanged(deposit);
    }

    @ParameterizedTest
    @EnumSource(value = UnassignedDeposit.Status.class, names = {"CONFIRMING", "DROPPED", "DEPOSIT_POSTING_TRIGGERED",
      "DEPOSIT_POSTING_FAILED", "RETURN_TRIGGERED", "RETURN_COMPLETED", "RETURN_POSTING_TRIGGERED",
      "DROP_POSTING_TRIGGERED", "DROP_POSTING_COMPLETED", "DROP_POSTING_FAILED", "RETURN_FEE_POSTING_TRIGGERED",
      "RETURN_FEE_POSTING_FAILED"})
    void shouldRefuseADepositThatCannotBeReturnedNow(UnassignedDeposit.Status status) throws Exception {
      // given
      var deposit = deposits.save(inStatus(status));

      // when
      var result = sendReturn(deposit, "op-not-now", BTC_RETURN_ADDRESS);

      // then
      assertRefused(result, HttpStatus.CONFLICT, ErrorCodes.DEPOSIT_NOT_RETURNABLE);
      assertThat(custodyService.validations()).isZero();
      assertThat(custodyService.networkFeeEstimates()).isZero();
      assertUnchanged(deposit);
    }

    @Test
    void shouldRefuseADepositDroppedAfterItsPosting() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT)
        .droppedAfterConfirmations(SOME_DEPOSIT_CLOCK).unassignedDeposit());

      // when
      var result = sendReturn(deposit, "op-dropped", BTC_RETURN_ADDRESS);

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.DEPOSIT_NOT_RETURNABLE,
        "Unassigned deposit %s cannot be returned: custody-service reported it dropped".formatted(deposit.publicId()));
      assertThat(custodyService.validations()).isZero();
      assertUnchanged(deposit);
      assertThat(list("").content()).singleElement().extracting(UnassignedDepositResponse::droppedAt)
        .isEqualTo(SOME_DEPOSIT_CLOCK.instant());
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownDeposit() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = postReturn(unknown, ALICE_KEY, "op-unknown", body(BTC_RETURN_ADDRESS, SOME_REASON));

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.UNASSIGNED_DEPOSIT_NOT_FOUND,
        "No unassigned deposit has the ID " + unknown);
    }

    @Test
    void shouldBeUnavailableWhenTheFeeEstimateIs() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      validAddress(AssetCode.BTC, BTC_RETURN_ADDRESS);
      custodyService.stubNetworkFeeError(AssetCode.BTC, 500, custodyApiError("CSW-CUS-0004", "Internal Server Error"));

      // when
      var result = sendReturn(deposit, "op-no-fee", BTC_RETURN_ADDRESS);

      // then
      assertRefused(result, HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.SERVICE_UNAVAILABLE);
      assertThat(custodyService.networkFeeEstimates(AssetCode.BTC)).isEqualTo(3);
      assertUnchanged(deposit);
    }

    @Test
    void shouldAnswerASanitisedErrorWhenTheFeeEstimateIsRefused() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));
      validAddress(AssetCode.BTC, BTC_RETURN_ADDRESS);
      custodyService.stubNetworkFeeBody(AssetCode.BTC, 400, "{\"code\": \"CSW-CUS-0001\"}");

      // when
      var result = sendReturn(deposit, "op-fee-refused", BTC_RETURN_ADDRESS);

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertUnchanged(deposit);
    }

    @Test
    void shouldTakeAnOperatorKeyOfThreeVisibleCharacters() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, USDT_DEPOSIT));
      validAddress(AssetCode.USDT_ERC20, ETH_RETURN_ADDRESS);

      // when
      var result = sendReturn(deposit, "a-1", ETH_RETURN_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }
  }

  @Nested
  class WhenTheRequestIsInvalid {

    @ParameterizedTest
    @ArgumentsSource(InvalidReturnUnassignedDepositRequestProvider.class)
    void shouldRefuseTheFieldAtFaultAndRecordNothing(ReturnUnassignedDepositRequest request,
      Map<String, List<String>> errors) throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));

      // when
      var result = postReturn(deposit.publicId(), ALICE_KEY, "op-invalid", objectMapper.writeValueAsString(request));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertUnchanged(deposit);
    }

    @Test
    void shouldRefuseAReasonThatIsNotWellFormedUnicode() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));

      // when
      var result = postReturn(deposit.publicId(), ALICE_KEY, "op-surrogate",
        "{\"destinationAddress\": \"" + BTC_RETURN_ADDRESS + "\", \"reason\": \"Sender \\ud800 asked\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("reason", List.of("must be well-formed Unicode")));
      assertUnchanged(deposit);
    }

    @Test
    void shouldRefuseADestinationThatIsNotWellFormedUnicode() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));

      // when
      var result = postReturn(deposit.publicId(), ALICE_KEY, "op-surrogate-address",
        "{\"destinationAddress\": \"bc1q\\ud800sender\", \"reason\": \"" + SOME_REASON + "\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("destinationAddress", List.of("must be well-formed Unicode")));
      assertThat(custodyService.validations()).isZero();
      assertUnchanged(deposit);
    }

    @ParameterizedTest
    @CsvSource({"ab", "a23456789012345678901234567890123456z", "'op key'", "op-é1"})
    void shouldRefuseAKeyThatIsNotThreeToThirtySixVisibleCharacters(String key) throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));

      // when
      var result = postReturn(deposit.publicId(), ALICE_KEY, key, body(BTC_RETURN_ADDRESS, SOME_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be 3 to 36 visible ASCII characters");
      assertUnchanged(deposit);
    }

    @Test
    void shouldRefuseAReturnWithoutAKey() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));

      // when
      var result = postReturn(deposit.publicId(), ALICE_KEY, null, body(BTC_RETURN_ADDRESS, SOME_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
      assertUnchanged(deposit);
    }

    @Test
    void shouldRefuseAPathIdThatIsNotAUuid() throws Exception {
      // when
      var result = mockMvc.perform(post("/ops/v1/unassigned-deposits/not-a-uuid/return")
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY)).header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-path")
        .contentType(MediaType.APPLICATION_JSON).content(body(BTC_RETURN_ADDRESS, SOME_REASON))).andReturn();

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST);
    }

    @Test
    void shouldRefuseTheReturnWithoutAnOperatorKey() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT));

      // when
      var result = mockMvc.perform(post(OpsRoutes.RETURN_UNASSIGNED_DEPOSIT, deposit.publicId())
        .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-no-operator").contentType(MediaType.APPLICATION_JSON)
        .content(body(BTC_RETURN_ADDRESS, SOME_REASON))).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
      assertUnchanged(deposit);
    }
  }

  @Nested
  class WhenSentAgain {

    @Test
    void shouldAnswerAReplayAndChangeNothingMore() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, USDT_DEPOSIT));
      validAddress(AssetCode.USDT_ERC20, ETH_RETURN_ADDRESS);
      var first = sendReturn(deposit, "op-replay", ETH_RETURN_ADDRESS);

      // when
      var second = sendReturn(deposit, "op-replay", ETH_RETURN_ADDRESS);

      // then
      assertThat(second.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(second, UnassignedDepositResponse.class)).usingRecursiveComparison()
        .isEqualTo(responseReader.read(first, UnassignedDepositResponse.class));
      assertThat(custodyService.validations()).isEqualTo(1);
      assertThat(onlyTransferRequests(deposit)).hasSize(1);
      assertThat(actionsOn(deposit)).hasSize(1);
    }

    @Test
    void shouldAnswerAReplayOfAnEarlierAttempt() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT)
        .returnRequested(new ReturnOrder("op-first", BTC_RETURN_ADDRESS, SOME_REASON, ALICE_USER),
          new CryptoAmount(BTC_FEE, Asset.BTC), SOME_ACTION_CLOCK)
        .unassignedDeposit()
        .returnFailed(null, "The custody vendor reports the send as failed", null, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit());
      validAddress(AssetCode.BTC, BTC_RETURN_ADDRESS);
      custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, BTC_FEE));
      sendReturn(deposit, "op-second", BTC_RETURN_ADDRESS);

      // when
      var result = sendReturn(deposit, "op-first", BTC_RETURN_ADDRESS);

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(onlyTransferRequests(deposit)).extracting(RequestTransferCommand::idempotencyReference)
        .containsExactly(deposit.key() + ":RETURN_TRIGGERED:2");
      assertThat(actionsOn(deposit)).hasSize(1);
    }

    @Test
    void shouldRefuseAnEarlierAttemptsKeyWithAnotherDestination() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT)
        .returnRequested(new ReturnOrder("op-first", BTC_RETURN_ADDRESS, SOME_REASON, ALICE_USER),
          new CryptoAmount(BTC_FEE, Asset.BTC), SOME_ACTION_CLOCK)
        .unassignedDeposit()
        .returnFailed(null, "The custody vendor reports the send as failed", null, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit());

      // when
      var result = sendReturn(deposit, "op-first", "bc1qanother0sender0address0for0the0test0z7y6");

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key op-first was already used for a different return");
      assertUnchanged(deposit);
    }

    @Test
    void shouldRefuseAKeyReusedWithAnotherDestination() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, USDT_DEPOSIT));
      validAddress(AssetCode.USDT_ERC20, ETH_RETURN_ADDRESS);
      sendReturn(deposit, "op-reused", ETH_RETURN_ADDRESS);

      // when
      var result = sendReturn(deposit, "op-reused", "0x3333333333333333333333333333333333333333");

      // then
      assertRefused(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED);
      assertThat(onlyTransferRequests(deposit)).hasSize(1);
      assertThat(actionsOn(deposit)).hasSize(1);
    }

    @Test
    void shouldApplyOneOfTwoReturnsSentAtOnce() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, USDT_DEPOSIT));
      validAddress(AssetCode.USDT_ERC20, ETH_RETURN_ADDRESS);
      var barrier = new CyclicBarrier(2);
      Callable<Integer> alice = () -> returnAfter(barrier, deposit, ALICE_KEY, "op-race-alice");
      Callable<Integer> bob = () -> returnAfter(barrier, deposit, BOB_KEY, "op-race-bob");

      // when
      var statuses = race(alice, bob);

      // then
      assertThat(statuses).containsExactlyInAnyOrder(HttpStatus.OK.value(), HttpStatus.CONFLICT.value());
      assertThat(onlyTransferRequests(deposit)).hasSize(1);
      assertThat(actionsOn(deposit)).hasSize(1);
    }

    private int returnAfter(CyclicBarrier barrier, UnassignedDeposit deposit, String operatorKey, String key)
      throws Exception {
      barrier.await(10, TimeUnit.SECONDS);
      return postReturn(deposit.publicId(), operatorKey, key, body(ETH_RETURN_ADDRESS, SOME_REASON)).getResponse()
        .getStatus();
    }

  }

  @Nested
  class WhenRetryingAPosting {

    @Test
    void shouldRetryARefusedDepositPostingAndRecordTheAction() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-1", retryBody(RETRY_REASON));

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, UnassignedDepositResponse.class).status())
        .isEqualTo(UnassignedDepositStatus.DEPOSIT_POSTING_TRIGGERED);
      assertThat(postingRequests(deposit, 1)).singleElement().usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(new PostingRequestedEvent(null, BTC_DEPOSIT_ADDRESS, deposit.key() + ":DEPOSIT_POSTING_TRIGGERED:2",
          UnassignedDeposit.DEPOSIT_RECEIVED, List.of(
            debit(Account.CUSTODY, com.cryptoswap.ledger.api.model.Asset.BTC, "0.01"),
            credit(Account.OWED_TO_UNKNOWN_SENDERS, com.cryptoswap.ledger.api.model.Asset.BTC, "0.01"))));
      assertThat(actionsOn(deposit)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETRY_UNASSIGNED_POSTING,
          SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString(), RETRY_REASON, Instant.EPOCH));
    }

    @Test
    void shouldRetryARefusedReturnPostingUnderTheAttemptsNextNumber() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED)
        .returnPosted(PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK).unassignedDeposit());

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-return", retryBody(RETRY_REASON));

      // then
      assertThat(responseReader.read(result, UnassignedDepositResponse.class).status())
        .isEqualTo(UnassignedDepositStatus.RETURN_POSTING_TRIGGERED);
      assertThat(postingRequests(deposit, 1)).extracting(PostingRequestedEvent::reference)
        .containsExactly(deposit.key() + ":RETURN_POSTING_TRIGGERED:1:2");
    }

    @Test
    void shouldRetryARefusedFeePostingAndRecordTheAction() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.RETURN_FEE_POSTING_FAILED));
      var fee = Objects.requireNonNull(Objects.requireNonNull(deposit.depositReturn()).networkFee());

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-fee", retryBody(RETRY_REASON));

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, UnassignedDepositResponse.class).status())
        .isEqualTo(UnassignedDepositStatus.RETURN_FEE_POSTING_TRIGGERED);
      assertThat(postingRequests(deposit, 1)).singleElement().usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(new PostingRequestedEvent(null, BTC_DEPOSIT_ADDRESS,
          deposit.key() + ":RETURN_FEE_POSTING_TRIGGERED:1:2", UnassignedDeposit.DEPOSIT_RETURN_FAILED, List.of(
            debit(Account.NETWORK_FEES, com.cryptoswap.ledger.api.model.Asset.BTC, fee.value().toPlainString()),
            credit(Account.CUSTODY, com.cryptoswap.ledger.api.model.Asset.BTC, fee.value().toPlainString()))));
      assertThat(actionsOn(deposit)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETRY_UNASSIGNED_POSTING,
          SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString(), RETRY_REASON, Instant.EPOCH));
    }

    @Test
    void shouldRetryARefusedDropPostingAndRecordTheAction() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DROP_POSTING_FAILED));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-drop", retryBody(RETRY_REASON));

      // then
      assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(result, UnassignedDepositResponse.class).status())
        .isEqualTo(UnassignedDepositStatus.DROP_POSTING_TRIGGERED);
      assertThat(postingRequests(deposit, 1)).singleElement().usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(new PostingRequestedEvent(null, BTC_DEPOSIT_ADDRESS, deposit.key() + ":DEPOSIT_DROPPED:2",
          UnassignedDeposit.DEPOSIT_DROPPED, List.of(
            debit(Account.OWED_TO_UNKNOWN_SENDERS, com.cryptoswap.ledger.api.model.Asset.BTC, "0.01"),
            credit(Account.CUSTODY, com.cryptoswap.ledger.api.model.Asset.BTC, "0.01"))));
      assertThat(actionsOn(deposit)).singleElement().usingRecursiveComparison().ignoringFields("id", "actedAt")
        .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETRY_UNASSIGNED_POSTING,
          SubjectType.UNASSIGNED_DEPOSIT, deposit.publicId().toString(), RETRY_REASON, Instant.EPOCH));
    }

    @ParameterizedTest
    @EnumSource(value = UnassignedDeposit.Status.class, mode = EnumSource.Mode.EXCLUDE, names = {
      "DEPOSIT_POSTING_FAILED", "RETURN_POSTING_FAILED", "DROP_POSTING_FAILED", "RETURN_FEE_POSTING_FAILED"})
    void shouldRefuseAStatusThatOffersNoRetry(UnassignedDeposit.Status status) throws Exception {
      // given
      var deposit = deposits.save(inStatus(status));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-not-offered", retryBody(RETRY_REASON));

      // then
      assertApiError(result, HttpStatus.CONFLICT, ErrorCodes.POSTING_RETRY_NOT_OFFERED,
        "Unassigned deposit %s offers no Posting retry in status %s".formatted(deposit.publicId(), status));
      assertNotRetried(deposit);
    }

    @Test
    void shouldAnswerNotFoundForAnUnknownDeposit() throws Exception {
      // given
      var unknown = UUID.randomUUID();

      // when
      var result = postRetry(unknown, ALICE_KEY, "op-retry-unknown", retryBody(RETRY_REASON));

      // then
      assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.UNASSIGNED_DEPOSIT_NOT_FOUND,
        "No unassigned deposit has the ID " + unknown);
    }

    @ParameterizedTest
    @ArgumentsSource(InvalidRetryUnassignedPostingRequestProvider.class)
    void shouldRefuseTheFieldAtFaultAndRecordNothing(RetryUnassignedPostingRequest request,
      Map<String, List<String>> errors) throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-invalid",
        objectMapper.writeValueAsString(request));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid", errors);
      assertNotRetried(deposit);
    }

    @Test
    void shouldRefuseAReasonThatIsNotWellFormedUnicode() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-surrogate",
        "{\"reason\": \"Ledger \\ud800 fixed\"}");

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
        Map.of("reason", List.of("must be well-formed Unicode")));
      assertNotRetried(deposit);
    }

    @ParameterizedTest
    @CsvSource({"ab", "a23456789012345678901234567890123456z"})
    void shouldRefuseAKeyThatIsNotThreeToThirtySixVisibleCharacters(String key) throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, key, retryBody(RETRY_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "The Idempotency-Key header must be 3 to 36 visible ASCII characters");
      assertNotRetried(deposit);
    }

    @Test
    void shouldRefuseARetryWithoutAKey() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, null, retryBody(RETRY_REASON));

      // then
      assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST,
        "Required header 'Idempotency-Key' is not present.");
      assertNotRetried(deposit);
    }

    @Test
    void shouldRefuseAPathIdThatIsNotAUuid() throws Exception {
      // when
      var result = mockMvc.perform(post("/ops/v1/unassigned-deposits/not-a-uuid/posting-retry")
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY)).header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-path")
        .contentType(MediaType.APPLICATION_JSON).content(retryBody(RETRY_REASON))).andReturn();

      // then
      assertRefused(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST);
    }

    @Test
    void shouldRefuseTheRetryWithoutAnOperatorKey() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));

      // when
      var result = mockMvc.perform(post(OpsRoutes.RETRY_UNASSIGNED_POSTING, deposit.publicId())
        .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "op-no-operator").contentType(MediaType.APPLICATION_JSON)
        .content(retryBody(RETRY_REASON))).andReturn();

      // then
      assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
      assertNotRetried(deposit);
    }

    @Test
    void shouldAnswerAReplayAndChangeNothingMore() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));
      var first = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-replay", retryBody(RETRY_REASON));

      // when
      var second = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-replay", retryBody(RETRY_REASON));

      // then
      assertThat(second.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
      assertThat(responseReader.read(second, UnassignedDepositResponse.class)).usingRecursiveComparison()
        .isEqualTo(responseReader.read(first, UnassignedDepositResponse.class));
      assertThat(onlyPostingRequests(deposit)).hasSize(1);
      assertThat(actionsOn(deposit)).hasSize(1);
    }

    @Test
    void shouldRefuseAKeyReusedWithAnotherReason() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));
      postRetry(deposit.publicId(), ALICE_KEY, "op-retry-reused", retryBody(RETRY_REASON));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-reused", retryBody("Another reason"));

      // then
      assertApiError(result, HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.IDEMPOTENCY_KEY_REUSED,
        "The Idempotency-Key op-retry-reused was already used for a different Posting retry");
      assertThat(onlyPostingRequests(deposit)).hasSize(1);
      assertThat(actionsOn(deposit)).hasSize(1);
    }

    @Test
    void shouldApplyOneOfTwoRetriesSentAtOnce() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));
      var barrier = new CyclicBarrier(2);
      Callable<Integer> alice = () -> retryAfter(barrier, deposit, ALICE_KEY, "op-retry-alice");
      Callable<Integer> bob = () -> retryAfter(barrier, deposit, BOB_KEY, "op-retry-bob");

      // when
      var statuses = race(alice, bob);

      // then
      assertThat(statuses).containsExactlyInAnyOrder(HttpStatus.OK.value(), HttpStatus.CONFLICT.value());
      assertThat(onlyPostingRequests(deposit)).hasSize(1);
      assertThat(actionsOn(deposit)).hasSize(1);
    }

    private int retryAfter(CyclicBarrier barrier, UnassignedDeposit deposit, String operatorKey, String key)
      throws Exception {
      barrier.await(10, TimeUnit.SECONDS);
      return postRetry(deposit.publicId(), operatorKey, key, retryBody(RETRY_REASON)).getResponse().getStatus();
    }
  }

  @Nested
  class WhenTheActionCannotBeRecorded {

    private static final String REFUSED_REASON = "The audit trail refuses this reason";

    @BeforeEach
    void refuseOneReason() {
      jdbcTemplate.execute("alter table exchange_operator_action add constraint chk_test_refused_return_reason "
        + "check (reason <> '" + REFUSED_REASON + "')");
    }

    @AfterEach
    void acceptEveryReason() {
      jdbcTemplate.execute("alter table exchange_operator_action drop check chk_test_refused_return_reason");
    }

    @Test
    void shouldLeaveTheDepositAsItWasAndPublishNothing() throws Exception {
      // given
      var deposit = deposits.save(postingCompleted(ETH_DEPOSIT_ADDRESS, USDT_DEPOSIT));
      validAddress(AssetCode.USDT_ERC20, ETH_RETURN_ADDRESS);

      // when
      var result = postReturn(deposit.publicId(), ALICE_KEY, "op-refused", body(ETH_RETURN_ADDRESS, REFUSED_REASON));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertUnchanged(deposit);
    }

    @Test
    void shouldLeaveARefusedPostingAsItWasAndPublishNoRetry() throws Exception {
      // given
      var deposit = deposits.save(inStatus(UnassignedDeposit.Status.DEPOSIT_POSTING_FAILED));

      // when
      var result = postRetry(deposit.publicId(), ALICE_KEY, "op-retry-refused", retryBody(REFUSED_REASON));

      // then
      assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.INTERNAL_ERROR,
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
      assertNotRetried(deposit);
    }
  }

  private static List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
    try (var executor = Executors.newFixedThreadPool(2)) {
      var statuses = new ArrayList<Integer>();
      for (var answer : executor.invokeAll(List.of(first, second), 30, TimeUnit.SECONDS)) {
        statuses.add(answer.get());
      }
      return statuses;
    }
  }

  private static UnassignedDeposit postingCompleted(String depositAddress, CryptoAmount amount) {
    return depositPostingCompleted("transfer-" + UUID.randomUUID(), depositAddress, amount);
  }

  private static UnassignedDeposit inStatus(UnassignedDeposit.Status status) {
    var transferId = "transfer-" + UUID.randomUUID();
    var confirming = UnassignedDeposit.createNew(BTC_DEPOSIT_ADDRESS,
      unassignedSeenDeposit(transferId, BTC_DEPOSIT,
        0),
      1, SOME_DEPOSIT_CLOCK).unassignedDeposit();
    var posted = depositPostingCompleted(transferId, BTC_DEPOSIT_ADDRESS, BTC_DEPOSIT);
    var order = new ReturnOrder("op-earlier", BTC_RETURN_ADDRESS, SOME_REASON, ALICE_USER);
    var fee = new CryptoAmount(BTC_FEE, Asset.BTC);
    return switch (status) {
      case CONFIRMING -> confirming;
      case DROPPED -> confirming.dropped(SOME_DEPOSIT_CLOCK).unassignedDeposit();
      case DEPOSIT_POSTING_TRIGGERED ->
        depositPostingTriggered(confirming);
      case DEPOSIT_POSTING_FAILED ->
        depositPostingTriggered(confirming)
          .depositPosted(PostingOutcome.REFUSED,
            SOME_DEPOSIT_CLOCK)
          .unassignedDeposit();
      case RETURN_TRIGGERED -> posted.returnRequested(order, fee, SOME_ACTION_CLOCK).unassignedDeposit();
      case RETURN_COMPLETED -> posted.returnRequested(order, fee, SOME_ACTION_CLOCK).unassignedDeposit()
        .returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit();
      case RETURN_POSTING_TRIGGERED -> posted.returnRequested(order, fee, SOME_ACTION_CLOCK).unassignedDeposit()
        .returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit()
        .returnPostingTriggered(SOME_DEPOSIT_CLOCK).unassignedDeposit();
      case DROP_POSTING_TRIGGERED -> dropPostingTriggered(posted);
      case DROP_POSTING_COMPLETED -> dropPostingTriggered(posted).dropPosted(PostingOutcome.POSTED,
        SOME_DEPOSIT_CLOCK).unassignedDeposit();
      case DROP_POSTING_FAILED -> dropPostingTriggered(posted).dropPosted(PostingOutcome.REFUSED,
        SOME_DEPOSIT_CLOCK).unassignedDeposit();
      case RETURN_FEE_POSTING_TRIGGERED -> returnFeePostingTriggered(posted.returnRequested(order, fee,
        SOME_ACTION_CLOCK).unassignedDeposit());
      case CONFIRMED -> confirming.confirmed(SOME_DEPOSIT_CLOCK).unassignedDeposit();
      case DEPOSIT_POSTING_COMPLETED -> posted;
      case RETURN_FAILED -> posted.returnRequested(order, fee, SOME_ACTION_CLOCK).unassignedDeposit()
        .returnFailed(null, "The custody vendor reports the send as failed", null, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();
      case RETURN_POSTING_COMPLETED -> posted.returnRequested(order, fee, SOME_ACTION_CLOCK).unassignedDeposit()
        .returnCompleted(RETURN_HASH, FEE_PAID, SOME_DEPOSIT_CLOCK).unassignedDeposit()
        .returnPostingTriggered(SOME_DEPOSIT_CLOCK).unassignedDeposit()
        .returnPosted(PostingOutcome.POSTED, SOME_DEPOSIT_CLOCK).unassignedDeposit();
      case RETURN_FEE_POSTING_COMPLETED, RETURN_FEE_POSTING_FAILED -> returnFeePostingTriggered(
        posted.returnRequested(order, fee, SOME_ACTION_CLOCK).unassignedDeposit())
        .returnFeePosted(status == UnassignedDeposit.Status.RETURN_FEE_POSTING_COMPLETED
          ? PostingOutcome.POSTED
          : PostingOutcome.REFUSED, SOME_DEPOSIT_CLOCK)
        .unassignedDeposit();
      default -> throw new IllegalArgumentException("No such deposit in the test: " + status);
    };
  }

  private static CryptoAmountResponse btc(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.exchange.api.model.Asset.BTC);
  }

  private void validAddress(AssetCode asset, String address) {
    validAddress(asset, address, Decision.PROCEED);
  }

  private void validAddress(AssetCode asset, String address, Decision screening) {
    custodyService.stubValidation(new AddressValidationResponse(asset, address, true, null, null));
    complianceService.stubScreeningForAnyUnassignedDeposit(screenedAssetOf(asset), address, screening);
  }

  private static com.cryptoswap.compliance.api.model.Asset screenedAssetOf(AssetCode asset) {
    return switch (asset) {
      case BTC -> com.cryptoswap.compliance.api.model.Asset.BTC;
      case ETH -> com.cryptoswap.compliance.api.model.Asset.ETH;
      case USDT_ERC20 -> com.cryptoswap.compliance.api.model.Asset.USDT;
      case USDC_ERC20 -> com.cryptoswap.compliance.api.model.Asset.USDC;
    };
  }

  private MvcResult sendReturn(UnassignedDeposit deposit, String key, String destination) throws Exception {
    return postReturn(deposit.publicId(), ALICE_KEY, key, body(destination, SOME_REASON));
  }

  private String body(String destination, String reason) {
    return objectMapper.writeValueAsString(new ReturnUnassignedDepositRequest(destination, reason));
  }

  private MvcResult postReturn(UUID publicId, String operatorKey, @Nullable String key, String body) throws Exception {
    var request = post(OpsRoutes.RETURN_UNASSIGNED_DEPOSIT, publicId)
      .header(HttpHeaders.AUTHORIZATION, bearer(operatorKey)).contentType(MediaType.APPLICATION_JSON).content(body);
    if (key != null) {
      request.header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key);
    }
    return mockMvc.perform(request).andReturn();
  }

  private String retryBody(String reason) {
    return objectMapper.writeValueAsString(new RetryUnassignedPostingRequest(reason));
  }

  private MvcResult postRetry(UUID publicId, String operatorKey, @Nullable String key, String body) throws Exception {
    var request = post(OpsRoutes.RETRY_UNASSIGNED_POSTING, publicId)
      .header(HttpHeaders.AUTHORIZATION, bearer(operatorKey)).contentType(MediaType.APPLICATION_JSON).content(body);
    if (key != null) {
      request.header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key);
    }
    return mockMvc.perform(request).andReturn();
  }

  private List<PostingRequestedEvent> postingRequests(UnassignedDeposit deposit, int count) {
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      return topic.await(record -> isPostingFor(deposit, record.key(), record.value()), count, RELAYED_WITHIN)
        .stream().map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class)).toList();
    }
  }

  private List<PostingRequestedEvent> onlyPostingRequests(UnassignedDeposit deposit) {
    postingRequests(deposit, 1);
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      return topic.readFor(record -> isPostingFor(deposit, record.key(), record.value()), NOTHING_WITHIN).stream()
        .map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class)).toList();
    }
  }

  private boolean isPostingFor(UnassignedDeposit deposit, String key, String value) {
    return deposit.depositAddress().equals(key)
      && objectMapper.readValue(value, PostingRequestedEvent.class).reference().startsWith(deposit.key() + ":");
  }

  private void assertNotRetried(UnassignedDeposit deposit) throws Exception {
    var stored = deposits.findByPublicId(deposit.publicId()).orElseThrow();
    assertThat(stored.getCurrentState()).isEqualTo(deposit.getCurrentState());
    assertThat(stored.postingRetries()).isEqualTo(deposit.postingRetries());
    assertThat(actionsOn(deposit)).isEmpty();
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      assertThat(topic.readFor(record -> isPostingFor(deposit, record.key(), record.value()), NOTHING_WITHIN))
        .isEmpty();
    }
  }

  private ReadPage list(String query) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.UNASSIGNED_DEPOSITS + query)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ReadPage.class);
  }

  private List<OperatorActionResponse> actionsOn(UnassignedDeposit deposit) throws Exception {
    var result = mockMvc.perform(get(OpsRoutes.OPERATOR_ACTIONS).header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .param("subjectType", SubjectType.UNASSIGNED_DEPOSIT.name())
      .param("subject", deposit.publicId().toString())).andReturn();
    assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    return objectMapper.readValue(result.getResponse().getContentAsString(), ActionPage.class).content();
  }

  private List<RequestTransferCommand> transferRequests(UnassignedDeposit deposit, int count) {
    try (var topic = new KafkaTestTopic(kafkaBrokers, transferTopic)) {
      return topic.await(record -> isFor(deposit, record.key(), record.value()), count, RELAYED_WITHIN).stream()
        .map(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
        .toList();
    }
  }

  private List<RequestTransferCommand> onlyTransferRequests(UnassignedDeposit deposit) {
    transferRequests(deposit, 1);
    try (var topic = new KafkaTestTopic(kafkaBrokers, transferTopic)) {
      return topic.readFor(record -> isFor(deposit, record.key(), record.value()), NOTHING_WITHIN).stream()
        .map(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
        .toList();
    }
  }

  private boolean isFor(UnassignedDeposit deposit, String key, String value) {
    return deposit.depositAddress().equals(key)
      && objectMapper.readValue(value, RequestTransferCommand.class).idempotencyReference()
        .startsWith(deposit.key() + ":");
  }

  private void assertUnchanged(UnassignedDeposit deposit) throws Exception {
    var stored = deposits.findByPublicId(deposit.publicId()).orElseThrow();
    assertThat(stored.getCurrentState()).isEqualTo(deposit.getCurrentState());
    assertThat(stored.depositReturn()).isEqualTo(deposit.depositReturn());
    assertThat(actionsOn(deposit)).isEmpty();
    try (var topic = new KafkaTestTopic(kafkaBrokers, transferTopic)) {
      assertThat(topic.readFor(record -> isFor(deposit, record.key(), record.value()), NOTHING_WITHIN)).isEmpty();
    }
  }

  private void assertRefused(MvcResult result, HttpStatus status, String code) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status.value());
    assertThat(responseReader.read(result, ApiError.class).code()).isEqualTo(code);
  }
}
