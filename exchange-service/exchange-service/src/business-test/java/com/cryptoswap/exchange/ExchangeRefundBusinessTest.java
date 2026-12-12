package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.failedStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.refundPendingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.refundedStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundAddressRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPosting;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRequest;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_EMAIL;
import static com.cryptoswap.exchange.test.fixtures.ReissueFixtures.SOME_REISSUE_REASON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.api.model.ReissueActionLinkRequest;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.SettledExchange;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

class ExchangeRefundBusinessTest extends BusinessTest {

  private static final VenueQuoteResponse LOWER_MAXIMUM_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "20",
    new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("0.1", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

  private static final CreateExchangeRequest WITHOUT_REFUND_ADDRESS = createExchangeRequestBuilder().refundAddress(null)
    .build();

  private static final CreateExchangeRequest WITHOUT_REFUND_ADDRESS_OR_EMAIL = createExchangeRequestBuilder()
    .refundAddress(null).email(null).build();

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final JdbcTemplate jdbcTemplate;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private ExchangeBusinessTestHelper helper;
  private SettledExchange settledExchange;
  private String key;

  private record Refusal(int httpStatus, Optional<ApiError> error) {

    static Refusal of(ExchangeServiceException exception) {
      return new Refusal(exception.httpStatus(), exception.error());
    }
  }

  @Autowired
  ExchangeRefundBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing, JdbcTemplate jdbcTemplate) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
    this.jdbcTemplate = jdbcTemplate;
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    postingTopic = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    screeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.screeningRequests());
    transferTopic = new KafkaTestTopic(context.kafkaBrokers(), context.transferRequests());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
    settledExchange = new SettledExchange(context.kafkaBrokers(), workflowClient, jdbcTemplate);
    key = UUID.randomUUID().toString();
  }

  @AfterEach
  void closeTopics() {
    settledExchange.close();
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  @Test
  void shouldAskCustodyServiceToRefundTheDepositLessTheFeeToTheRefundAddress() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow());

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundOf(created));
    assertThat(exchangeServiceClient.exchange(created.exchangeId())).isEqualTo(refundExchangeResponse(
      created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.FAILED,
      refundResponse(RefundState.REFUNDING, "0.4999", null), false));
  }

  @Test
  void shouldBeRefundedAndRecordTheRefundOnceCustodyServiceConfirmedIt() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow());
    helper.publishDecision(created, Decision.PROCEED);
    transferTopic.await(keyedBy(created), 1, PATIENCE);

    // when
    otherServices.send(context.transferResults(), created.exchangeId().toString(), objectMapper.writeValueAsString(
      completed(refundOf(created), SOME_REFUND_HASH, new BigDecimal("0.00009"), AssetCode.BTC)));

    // then
    assertThat(postingTopic.await(refundPostingOf(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(refundPosting(created.exchangeId(), Asset.BTC, "0.5", "0.4999", "0.0001", "0.00009"));
    assertThat(exchangeServiceClient.exchange(created.exchangeId())).isEqualTo(refundExchangeResponse(
      created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, ExchangeStatus.REFUNDED,
      refundResponse(RefundState.REFUNDED, "0.4999", SOME_REFUND_HASH), false));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundPendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        failedStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldAnswerNothingToRefundAndRequestNoTransferOrPostingWhenTheFeeEqualsTheDeposit() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.5")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow());

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    helper.awaitAnswer(refundExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, ExchangeStatus.FAILED, refundResponse(RefundState.NOTHING_TO_REFUND), false));
    settledExchange.await(created, PATIENCE);
    assertThat(transferTopic.readToEnd(keyedBy(created))).isEmpty();
    assertThat(postingTopic.readToEnd(refundPostingOf(created))).isEmpty();
  }

  @Test
  void shouldAskForTheRefundPostingOnceWhenTheResultIsRedelivered() {
    // given
    givenEveryCheckPasses();
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    var created = screeningRequested(helper.createdWithRunningWorkflow());
    helper.publishDecision(created, Decision.PROCEED);
    transferTopic.await(keyedBy(created), 1, PATIENCE);
    var result = objectMapper.writeValueAsString(
      completed(refundOf(created), SOME_REFUND_HASH, new BigDecimal("0.00009"), AssetCode.BTC));
    otherServices.send(context.transferResults(), created.exchangeId().toString(), result);

    // when
    otherServices.send(context.transferResults(), created.exchangeId().toString(), result);

    // then
    assertThat(postingTopic.await(refundPostingOf(created), 1, PATIENCE)).hasSize(1);
    settledExchange.await(created, PATIENCE);
    assertThat(postingTopic.readToEnd(refundPostingOf(created))).hasSize(1);
  }

  @Test
  void shouldAnswerRefundPendingAndRequestNoTransferWhenNoRefundAddressIsOnFile() {
    // given
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));
    settledExchange.await(created, PATIENCE);
    assertThat(transferTopic.readToEnd(keyedBy(created))).isEmpty();
  }

  @Test
  void shouldEmailNoOneAboutAnExchangeCreatedWithoutAnEmail() {
    // given
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(createExchangeRequestBuilder()
      .refundAddress(null).email(null).build()));

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));
    settledExchange.await(created, PATIENCE);
    assertThat(postmark.sentAbout(created.exchangeId())).isEmpty();
  }

  @Test
  void shouldRefuseARefundAddressWithTheWrongActionSecretAndChangeNothing() {
    // given
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class, () -> exchangeServiceClient.giveRefundAddress(
      created.exchangeId(), key, refundAddressRequestBuilder().actionSecret("x".repeat(43)).build()));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(403, Optional.of(apiError(HttpStatus.FORBIDDEN,
      ErrorCodes.ACTION_SECRET_REFUSED, "The action secret does not allow acting on Exchange %s"
        .formatted(created.exchangeId())))));
    assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .isEqualTo(refundPending(created, RefundState.NO_REFUND_ADDRESS));
    settledExchange.await(created, PATIENCE);
    assertThat(transferTopic.readToEnd(keyedBy(created))).isEmpty();
  }

  @Test
  void shouldAskCustodyServiceToRefundToTheRefundAddressTheGuestGave() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));

    // when
    var actual = exchangeServiceClient.giveRefundAddress(created.exchangeId(), key, REFUND_ADDRESS_REQUEST);

    // then
    assertThat(actual).isEqualTo(refundPending(created, RefundState.REFUNDING));
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundOf(created));
  }

  @Test
  void shouldAskCustodyServiceToRefundToTheRefundAddressAnOperatorSet() throws Exception {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));

    // when
    var actual = setRefundAddressAsOperator(created);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundOf(created));
  }

  @Test
  void shouldRefundToTheRefundAddressGivenWithTheTokenEmailedToTheGuest() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));
    var token = emailedActionToken(created.exchangeId(), "Your Exchange needs a Refund Address");

    // when
    var actual = exchangeServiceClient.giveRefundAddress(created.exchangeId(), key,
      refundAddressRequestBuilder().actionSecret(token).build());

    // then
    assertThat(actual).isEqualTo(refundPending(created, RefundState.REFUNDING));
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundOf(created));
  }

  @Test
  void shouldRefundToTheRefundAddressGivenWithTheLinkAnOperatorReissued() throws Exception {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS_OR_EMAIL));
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));
    var reissued = reissueActionLinkAsOperator(created);
    assertThat(reissued.statusCode()).as(reissued.body()).isEqualTo(200);
    var token = emailedActionToken(created.exchangeId(), "A new link to give a Refund Address");

    // when
    var actual = exchangeServiceClient.giveRefundAddress(created.exchangeId(), key,
      refundAddressRequestBuilder().actionSecret(token).build());

    // then
    assertThat(actual).isEqualTo(refundPending(created, RefundState.REFUNDING));
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundOf(created));
  }

  @Test
  void shouldRequestOneRefundWhenTheRefundAddressIsSentAgainWithTheSameKey() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), key, REFUND_ADDRESS_REQUEST);
    transferTopic.await(keyedBy(created), 1, PATIENCE);

    // when
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), key, REFUND_ADDRESS_REQUEST);

    // then
    settledExchange.await(created, PATIENCE);
    assertThat(transferTopic.readToEnd(keyedBy(created)))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundOf(created));
  }

  @Test
  void shouldBeRefundedOnceTheRefundToTheGivenAddressIsConfirmed() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = screeningRequested(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(refundPending(created, RefundState.NO_REFUND_ADDRESS));
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), key, REFUND_ADDRESS_REQUEST);
    transferTopic.await(keyedBy(created), 1, PATIENCE);

    // when
    otherServices.send(context.transferResults(), created.exchangeId().toString(), objectMapper.writeValueAsString(
      completed(refundOf(created), SOME_REFUND_HASH, new BigDecimal("0.00009"), AssetCode.BTC)));

    // then
    assertThat(postingTopic.await(refundPostingOf(created), 1, PATIENCE)).hasSize(1);
    helper.awaitAnswer(refundExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH,
      ExchangeStatus.REFUNDED, refundResponse(RefundState.REFUNDED, "0.4999", SOME_REFUND_HASH), false));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundPendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        failedStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  private static ExchangeResponse refundPending(ExchangeResponse created, RefundState state) {
    return refundExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH,
      ExchangeStatus.REFUND_PENDING, refundResponse(state), false);
  }

  private ExchangeResponse screeningRequested(ExchangeResponse created) {
    venueService.stubQuote(LOWER_MAXIMUM_QUOTE);
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishRefundAddressCleared(created);
    return created;
  }

  private HttpResponse<String> setRefundAddressAsOperator(ExchangeResponse created)
    throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE_REFUND_ADDRESS.replace("{exchangeId}", created.exchangeId().toString());
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "business-refund-address-1")
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new SetRefundAddressRequest(SOME_REFUND_ADDRESS, "Guest lost the link"))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> reissueActionLinkAsOperator(ExchangeResponse created)
    throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE_ACTION_LINK.replace("{exchangeId}", created.exchangeId().toString());
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "business-action-link-1")
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ReissueActionLinkRequest(SOME_REISSUE_EMAIL, SOME_REISSUE_REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }

  private static RequestTransferCommand refundOf(ExchangeResponse created) {
    return refundRequest(created.exchangeId(), AssetCode.BTC, "0.4999", SOME_REFUND_ADDRESS);
  }

  private java.util.function.Predicate<org.apache.kafka.clients.consumer.ConsumerRecord<String, String>> refundPostingOf(
    ExchangeResponse created) {
    var reference = created.exchangeId() + ":REFUND_POSTING_TRIGGERED";
    return record -> keyedBy(created).test(record)
      && objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference().equals(reference);
  }
}
