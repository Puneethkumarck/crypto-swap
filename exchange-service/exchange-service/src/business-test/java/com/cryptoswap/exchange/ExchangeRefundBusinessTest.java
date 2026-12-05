package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.failedStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.refundedStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPosting;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import io.grpc.StatusRuntimeException;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;

// A deposit outside the pair's limits is refunded to the Refund Address (#30): once screened clear, exchange-service
// reads the limits again from venue-service, finds the 0.5 BTC received above them, reads custody-service's fee
// estimate and asks custody-service to send the rest back, then asks ledger-service to record the refund. The test
// plays the other services' results on their result topics; venue-service and custody-service's reads are WireMock
// stubs.
class ExchangeRefundBusinessTest extends BusinessTest {

  // Long enough for a record published after the last one awaited to reach its topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  // The pair's terms once the Venue lowered its maximum to 0.1 BTC, below the deposit.
  private static final VenueQuoteResponse LOWER_MAXIMUM_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "20",
    new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("0.1", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangeRefundBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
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
  }

  @AfterEach
  void closeTopics() {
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
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        failedStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // A deposit no larger than the fee cannot be sent back: the Exchange is Failed with nothing to refund, and no
  // transfer is requested.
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
    assertThat(transferTopic.readFor(keyedBy(created), QUIET)).isEmpty();
    assertThat(postingTopic.readFor(refundPostingOf(created), QUIET)).isEmpty();
  }

  // custody-service publishes at least once, so its result can arrive twice: the refund is recorded in the Ledger once.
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
    assertThat(postingTopic.readFor(refundPostingOf(created), QUIET)).hasSize(1);
  }

  // The Refund Address is optional (#3): with none on file the Exchange stops for an operator, who has to ask the
  // Guest for one, and no transfer is requested.
  @Test
  void shouldAnswerNoRefundAddressAndRequestNoTransferWhenNoneIsOnFile() {
    // given
    givenEveryCheckPasses();
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      createExchangeRequestBuilder().refundAddress(null).build());
    await().atMost(PATIENCE).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .untilAsserted(() -> assertThat(helper.workflowStatus(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
    screeningRequested(created);

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    helper.awaitAnswer(refundExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, ExchangeStatus.FAILED, refundResponse(RefundState.NO_REFUND_ADDRESS), true));
    assertThat(transferTopic.readFor(keyedBy(created), QUIET)).isEmpty();
  }

  // Creates nothing itself: takes the created Exchange through its deposit and Posting to the screening request, and
  // lowers the Venue's maximum below its deposit, so the check after screening finds it outside the limits.
  private ExchangeResponse screeningRequested(ExchangeResponse created) {
    venueService.stubQuote(LOWER_MAXIMUM_QUOTE);
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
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
