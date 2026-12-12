package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.awaitingApprovalStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.exchangingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.refundPendingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.approvalRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.awaitingApprovalExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.unapprovedRefundExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.unapprovedRefundReference;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRequest;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.ApprovalAnswer;
import com.cryptoswap.exchange.api.model.ApprovalDecision;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.api.model.FailedReason;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.client.ExchangeServiceException;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.SettledExchange;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class ExchangeApprovalBusinessTest extends BusinessTest {

  private static final String FRESH_RECEIVE = "9.69054875";

  private static final VenueQuoteResponse LOWER_PRICE_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "19.5",
    new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("100", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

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
  ExchangeApprovalBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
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
  void shouldWaitForTheGuestsAnswerAndRequestNoTransferWhenTheEstimateDrifted() {
    // given
    var created = screeningRequested();

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    var awaiting = awaitAwaitingApproval(created);
    assertThat(awaiting).isEqualTo(awaitingApproval(created, deadlineOf(awaiting), null));
    settledExchange.await(created, PATIENCE);
    assertThat(transferTopic.readToEnd(keyedBy(created))).isEmpty();
  }

  @Test
  void shouldSweepTheDepositOnceTheGuestApproves() {
    // given
    var created = screeningRequested();
    helper.publishDecision(created, Decision.PROCEED);
    var awaiting = awaitAwaitingApproval(created);

    // when
    var actual = exchangeServiceClient.answerApproval(created.exchangeId(), key,
      approvalRequestBuilder().answer(ApprovalDecision.APPROVE).build());

    // then
    assertThat(actual).isEqualTo(awaitingApproval(created, deadlineOf(awaiting), ApprovalAnswer.APPROVED));
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(sweepRequest(created.exchangeId(), AssetCode.BTC, "0.5", SOME_FUNDING_ADDRESS));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        awaitingApprovalStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldSweepTheDepositOnceTheGuestApprovesWithTheTokenEmailedToThem() {
    // given
    var created = screeningRequested();
    helper.publishDecision(created, Decision.PROCEED);
    var awaiting = awaitAwaitingApproval(created);
    var token = emailedActionToken(created.exchangeId(), "Your Exchange needs your answer");

    // when
    var actual = exchangeServiceClient.answerApproval(created.exchangeId(), key,
      approvalRequestBuilder().answer(ApprovalDecision.APPROVE).actionSecret(token).build());

    // then
    assertThat(actual).isEqualTo(awaitingApproval(created, deadlineOf(awaiting), ApprovalAnswer.APPROVED));
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(sweepRequest(created.exchangeId(), AssetCode.BTC, "0.5", SOME_FUNDING_ADDRESS));
  }

  @Test
  void shouldRefundTheDepositToTheRefundAddressOnceTheGuestDeclines() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    var created = screeningRequested();
    helper.publishRefundAddressCleared(created);
    helper.publishDecision(created, Decision.PROCEED);
    awaitAwaitingApproval(created);

    // when
    exchangeServiceClient.answerApproval(created.exchangeId(), key,
      approvalRequestBuilder().answer(ApprovalDecision.DECLINE).build());

    // then
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundRequest(unapprovedRefundReference(created.exchangeId()), created.exchangeId(),
        AssetCode.BTC, "0.4999", SOME_REFUND_ADDRESS));
    helper.awaitAnswer(unapprovedRefundExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, FailedReason.ESTIMATE_DECLINED, refundResponse(RefundState.REFUNDING, "0.4999", null)));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        awaitingApprovalStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundPendingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldRefuseAnAnswerWithTheWrongActionSecretAndChangeNothing() {
    // given
    var created = screeningRequested();
    helper.publishDecision(created, Decision.PROCEED);
    var awaiting = awaitAwaitingApproval(created);

    // when
    var actual = catchThrowableOfType(ExchangeServiceException.class, () -> exchangeServiceClient.answerApproval(
      created.exchangeId(), key, approvalRequestBuilder().actionSecret("x".repeat(43)).build()));

    // then
    assertThat(Refusal.of(actual)).isEqualTo(new Refusal(403, Optional.of(apiError(HttpStatus.FORBIDDEN,
      ErrorCodes.ACTION_SECRET_REFUSED, "The action secret does not allow acting on Exchange %s"
        .formatted(created.exchangeId())))));
    assertThat(exchangeServiceClient.exchange(created.exchangeId())).isEqualTo(awaiting);
    settledExchange.await(created, PATIENCE);
    assertThat(transferTopic.readToEnd(keyedBy(created))).isEmpty();
  }

  private ExchangeResponse screeningRequested() {
    givenEveryCheckPasses();
    givenTheVenueGivesItsFundingAddress();
    var created = helper.createdWithRunningWorkflow();
    venueService.stubQuote(LOWER_PRICE_QUOTE);
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  private ExchangeResponse awaitAwaitingApproval(ExchangeResponse created) {
    return await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.AWAITING_APPROVAL);
  }

  private static ExchangeResponse awaitingApproval(ExchangeResponse created, Instant deadline,
    @org.jspecify.annotations.Nullable ApprovalAnswer answer) {
    return awaitingApprovalExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH,
      FRESH_RECEIVE, deadline, answer);
  }

  private static Instant deadlineOf(ExchangeResponse read) {
    return Objects.requireNonNull(read.approval()).deadline();
  }
}
