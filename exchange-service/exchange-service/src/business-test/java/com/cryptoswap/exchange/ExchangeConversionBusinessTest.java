package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.exchangingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.sendingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.sendingExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.withdrawCommand;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.failedOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.filledSecondOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.partFilledOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.placeOrderCommand;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPosting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;

// The swept amount is converted on the Venue with Venue Orders (#26): exchange-service asks venue-service to sell it,
// records each order's fill in the Ledger, re-prices the part of the remainder that can still sell and keeps the part
// that cannot as Margin. Once the conversion has ended the payout is requested (#28). The test plays venue-service and
// ledger-service on their topics.
class ExchangeConversionBusinessTest extends BusinessTest {

  // Long enough for a record published after the last one awaited to reach its topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private KafkaTestTopic watchTopic;
  private KafkaTestTopic orderTopic;
  private KafkaTestTopic withdrawTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangeConversionBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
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
    watchTopic = new KafkaTestTopic(context.kafkaBrokers(), context.watchRequests());
    orderTopic = new KafkaTestTopic(context.kafkaBrokers(), context.orderRequests());
    withdrawTopic = new KafkaTestTopic(context.kafkaBrokers(), context.withdrawRequests());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
  }

  @AfterEach
  void closeTopics() {
    withdrawTopic.close();
    orderTopic.close();
    watchTopic.close();
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  @Test
  void shouldRecordAPartFillWithItsStepLeftoverAsMarginAndSellTheTradableRemainder() {
    // given
    var created = firstOrderRequested();

    // when
    helper.publishOrderResult(partFilledOrderResult(created.exchangeId()).build());

    // then
    var posting = postingOf(created, 1);
    assertThat(posting).usingRecursiveComparison().isEqualTo(venueOrderPosting(created.exchangeId(), 1, List.of(
      debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.3"), credit(Account.VENUE, Asset.BTC, "0.3"),
      debit(Account.VENUE, Asset.ETH, "4.8"), credit(Account.OWED_TO_GUESTS, Asset.ETH, "4.8"),
      debit(Account.VENUE_FEES, Asset.ETH, "0.0048"), credit(Account.VENUE, Asset.ETH, "0.0048"),
      debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.01"), credit(Account.MARGIN, Asset.BTC, "0.01"))));
    helper.publishPosted(posting);
    assertThat(orderTopic.await(keyedBy(created), 2, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), PlaceVenueOrderCommand.class))
      .containsExactly(placeOrderCommand(created.exchangeId(), 1, "0.5"),
        placeOrderCommand(created.exchangeId(), 2, "0.19"));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // The net proceeds, 7.84 ETH less 0.00784 ETH of Venue fees, times one less the Margin of 0.005: 7.7929992 ETH.
  @Test
  void shouldEndTheConversionOnceNothingIsLeftToSellAndRequestThePayout() {
    // given
    var created = firstOrderRequested();
    helper.publishOrderResult(partFilledOrderResult(created.exchangeId()).build());
    helper.publishPosted(postingOf(created, 1));
    orderTopic.await(keyedBy(created), 2, PATIENCE);

    // when
    helper.publishOrderResult(filledSecondOrderResult(created.exchangeId()).build());

    // then
    var posting = postingOf(created, 2);
    assertThat(posting).usingRecursiveComparison().isEqualTo(venueOrderPosting(created.exchangeId(), 2, List.of(
      debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.19"), credit(Account.VENUE, Asset.BTC, "0.19"),
      debit(Account.VENUE, Asset.ETH, "3.04"), credit(Account.OWED_TO_GUESTS, Asset.ETH, "3.04"),
      debit(Account.VENUE_FEES, Asset.ETH, "0.00304"), credit(Account.VENUE, Asset.ETH, "0.00304"))));
    helper.publishPosted(posting);
    assertThat(withdrawTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), WithdrawCommand.class))
      .containsExactly(withdrawCommand(created.exchangeId(), "7.7929992", SOME_RECIPIENT_ADDRESS));
    assertThat(orderTopic.readFor(keyedBy(created), QUIET)).hasSize(2);
    assertThat(exchangeServiceClient.exchange(created.exchangeId())).isEqualTo(sendingExchangeResponse(
      created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, false));
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH),
        sendingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldAnswerDelayedAndPostNothingWhenTheOrderFails() {
    // given
    var created = firstOrderRequested();

    // when
    helper.publishOrderResult(failedOrderResult(created.exchangeId(), 1).build());

    // then
    helper.awaitAnswer(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, true));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(helper.workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    assertThat(postingTopic.readFor(orderPostingOf(created, 1), QUIET)).isEmpty();
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // An Exchange whose swept amount the Ledger recorded and whose first Venue Order venue-service has received.
  private ExchangeResponse firstOrderRequested() {
    givenEveryCheckPasses();
    givenTheVenueGivesItsFundingAddress();
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    transferTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishSweepCompleted(created);
    watchTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishCredited(created);
    helper.publishSweepPosted(created);
    orderTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  // The Posting request of the Exchange's Venue Order number n, once ledger-service has received it.
  private PostingRequestedEvent postingOf(ExchangeResponse created, int number) {
    return postingWith(created, venueOrderPostingReference(created.exchangeId(), number));
  }

  private PostingRequestedEvent postingWith(ExchangeResponse created, String reference) {
    return postingTopic.await(postingOf(created, reference), 1, PATIENCE).stream()
      .map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .findFirst()
      .orElseThrow();
  }

  private Predicate<ConsumerRecord<String, String>> orderPostingOf(ExchangeResponse created, int number) {
    return postingOf(created, venueOrderPostingReference(created.exchangeId(), number));
  }

  private Predicate<ConsumerRecord<String, String>> postingOf(ExchangeResponse created, String reference) {
    return record -> keyedBy(created).test(record)
      && objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference().equals(reference);
  }
}
