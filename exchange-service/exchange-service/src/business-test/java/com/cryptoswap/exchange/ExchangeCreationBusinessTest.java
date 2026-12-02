package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangeResponse;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import com.cryptoswap.exchange.client.ServiceUnavailableException;
import io.grpc.StatusRuntimeException;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;

// A Guest creates an Exchange of 0.5 BTC for ETH through exchange-service-client and reads it back.
// venue-service quotes the guest-estimate spec's worked example. custody-service and compliance-service
// are stubs that answer for whichever Exchange ID creation makes, with the timeouts the service ships,
// and the Exchange Workflow runs on the Temporal dev server.
class ExchangeCreationBusinessTest extends BusinessTest {

  private static final ValidateAddressRequest VALIDATE_RECIPIENT = new ValidateAddressRequest(AssetCode.ETH,
    SOME_RECIPIENT_ADDRESS);
  private static final ValidateAddressRequest VALIDATE_REFUND = new ValidateAddressRequest(AssetCode.BTC,
    SOME_REFUND_ADDRESS);
  private static final Duration DEPOSIT_WINDOW = Duration.ofHours(24);

  private final WorkflowClient workflowClient;
  private String key;

  // What a refused call carries.
  private record Refusal(int httpStatus, Optional<ApiError> error) {

    static Refusal of(ExchangeServiceException exception) {
      return new Refusal(exception.httpStatus(), exception.error());
    }
  }

  @Autowired
  ExchangeCreationBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper,
    WorkflowClient workflowClient) {
    super(port, objectMapper);
    this.workflowClient = workflowClient;
  }

  @BeforeEach
  void newKey() {
    key = UUID.randomUUID().toString();
  }

  @Test
  void shouldCreateAnExchangeTheGuestCanReadBackWithItsWorkflowRunning() {
    // given
    givenEveryCheckPasses();
    var before = Instant.now();
    var created = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);

    // when
    var actual = exchangeServiceClient.exchange(created.exchangeId());

    // then
    assertThat(actual).isEqualTo(exchangeResponse(created.exchangeId(), created.depositDeadline()));
    assertThat(created.exchangeId().version()).isEqualTo(4);
    assertThat(created.depositDeadline()).isBetween(before.plus(DEPOSIT_WINDOW), Instant.now().plus(DEPOSIT_WINDOW));
    await().atMost(Duration.ofSeconds(20)).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .untilAsserted(() -> assertThat(workflowStatus(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
  }

  @Test
  void shouldAnswerAReplayWithTheSameExchange() {
    // given
    givenEveryCheckPasses();
    var created = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);

    // when
    var actual = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(actual).isEqualTo(created);
    assertThat(custodyService.assignedExchangeIds()).containsExactly(created.exchangeId());
  }

  @Test
  void shouldRefuseTheSameKeyWithAnotherRequest() {
    // given
    givenEveryCheckPasses();
    exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);
    var other = createExchangeRequestBuilder().recipientAddress("0x0000000000000000000000000000000000000001").build();

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(key, other));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(422, Optional.of(apiError(HttpStatus.UNPROCESSABLE_CONTENT,
      ErrorCodes.IDEMPOTENCY_KEY_REUSED, "The Idempotency-Key %s was already used for a different request"
        .formatted(key)))));
  }

  @Test
  void shouldRefuseAKeyThatIsNotAUuid() {
    // given
    givenEveryCheckPasses();

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange("not-a-uuid", CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(400, Optional.of(apiError(HttpStatus.BAD_REQUEST,
      ErrorCodes.INVALID_REQUEST, "The Idempotency-Key header must be a random (version 4) UUID"))));
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAnInvalidRecipientAddressAndTakeNoDepositAddress() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, SOME_RECIPIENT_ADDRESS, false,
      AddressRefusalReason.NOT_VALID_ON_NETWORK, "Bad checksum"));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(400, Optional.of(apiError(HttpStatus.BAD_REQUEST,
      ErrorCodes.INVALID_RECIPIENT_ADDRESS, "The Recipient Address is not a valid ETH address: it fails the "
        + "Ethereum network's check, which is often a typing mistake"))));
    assertThat(complianceService.screenings()).isZero();
    assertThat(custodyService.assignedExchangeIds()).isEmpty();
  }

  @Test
  void shouldRefuseARecipientAddressScreeningRefusesAndTakeNoDepositAddress() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
    custodyService.stubValidation(valid(VALIDATE_REFUND));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
      SOME_RECIPIENT_ADDRESS, Decision.REFUSE);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(400, Optional.of(apiError(HttpStatus.BAD_REQUEST,
      ErrorCodes.RECIPIENT_ADDRESS_REFUSED,
      "The Recipient Address cannot be used for an Exchange; give another address or contact support"))));
    assertThat(custodyService.assignedExchangeIds()).isEmpty();
  }

  @Test
  void shouldReportAnUnavailableCustodyServiceTheGuestMayRetry() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidationFault(VALIDATE_RECIPIENT);

    // when
    var actual = catchThrowableOfType(ServiceUnavailableException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(actual.error()).isEqualTo(apiError(HttpStatus.SERVICE_UNAVAILABLE, ServiceUnavailableException.CODE,
      "Service Unavailable"));
  }

  @Test
  void shouldGiveTheSameDepositAddressToARetryAfterAFailurePartWay() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
    custodyService.stubValidation(valid(VALIDATE_REFUND));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
      SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
    custodyService.stubAssignmentForAnyExchangeOnTheSecondTry(AssetCode.BTC, SOME_DEPOSIT_ADDRESS);
    var firstTry = catchThrowableOfType(ServiceUnavailableException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));

    // when
    var actual = exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST);

    // then
    assertThat(firstTry.error().code()).isEqualTo(ServiceUnavailableException.CODE);
    assertThat(custodyService.assignedExchangeIds()).containsExactly(actual.exchangeId(), actual.exchangeId());
    assertThat(actual.depositAddress()).isEqualTo(SOME_DEPOSIT_ADDRESS);
  }

  // custody-service-client reads for 5 s: a slower answer is unavailable, and the Guest hears so well
  // before exchange-service-client's own read timeout.
  @Test
  void shouldAnswerASlowCustodyServiceBeforeTheClientTimesOut() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidationLate(valid(VALIDATE_RECIPIENT), Duration.ofSeconds(6));

    // when
    var actual = catchThrowableOfType(ServiceUnavailableException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(actual.error().code()).isEqualTo(ServiceUnavailableException.CODE);
  }

  // Each call answers within its own read timeout, but together they pass the 15 s creation budget:
  // the Guest gets the retryable 503 before exchange-service-client's 17 s read timeout.
  @Test
  void shouldAnswerWithinTheCreationBudgetWhenEveryCallIsSlow() {
    // given
    var slow = Duration.ofMillis(4_500);
    venueService.stubQuoteLate(BTC_ETH_QUOTE, slow);
    custodyService.stubValidationLate(valid(VALIDATE_RECIPIENT), slow);
    custodyService.stubValidationLate(valid(VALIDATE_REFUND), slow);
    complianceService.stubScreeningForAnyExchangeLate(com.cryptoswap.compliance.api.model.Asset.ETH,
      SOME_RECIPIENT_ADDRESS, Decision.PROCEED, slow);
    custodyService.stubAssignmentForAnyExchange(AssetCode.BTC, SOME_DEPOSIT_ADDRESS);

    // when
    var actual = catchThrowableOfType(ServiceUnavailableException.class,
      () -> exchangeServiceClient.createExchange(key, CREATE_EXCHANGE_REQUEST));

    // then
    assertThat(actual.error().code()).isEqualTo(ServiceUnavailableException.CODE);
  }

  private void givenEveryCheckPasses() {
    venueService.stubQuote(BTC_ETH_QUOTE);
    custodyService.stubValidation(valid(VALIDATE_RECIPIENT));
    custodyService.stubValidation(valid(VALIDATE_REFUND));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH,
      SOME_RECIPIENT_ADDRESS, Decision.PROCEED);
    custodyService.stubAssignmentForAnyExchange(AssetCode.BTC, SOME_DEPOSIT_ADDRESS);
  }

  private static AddressValidationResponse valid(ValidateAddressRequest request) {
    return new AddressValidationResponse(request.asset(), request.address(), true, null, null);
  }

  private WorkflowExecutionStatus workflowStatus(UUID exchangeId) {
    var request = DescribeWorkflowExecutionRequest.newBuilder()
      .setNamespace(workflowClient.getOptions().getNamespace())
      .setExecution(WorkflowExecution.newBuilder().setWorkflowId(exchangeId.toString()))
      .build();
    return workflowClient.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(request)
      .getWorkflowExecutionInfo().getStatus();
  }
}
