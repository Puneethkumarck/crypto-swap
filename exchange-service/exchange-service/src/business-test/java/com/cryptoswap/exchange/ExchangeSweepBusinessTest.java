package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.exchangingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangingExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPosting;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.watchRequest;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.placeOrderCommand;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.SettledExchange;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

class ExchangeSweepBusinessTest extends BusinessTest {

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final JdbcTemplate jdbcTemplate;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private KafkaTestTopic watchTopic;
  private KafkaTestTopic orderTopic;
  private ExchangeBusinessTestHelper helper;
  private SettledExchange settledExchange;

  @Autowired
  ExchangeSweepBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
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
    watchTopic = new KafkaTestTopic(context.kafkaBrokers(), context.watchRequests());
    orderTopic = new KafkaTestTopic(context.kafkaBrokers(), context.orderRequests());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
    settledExchange = new SettledExchange(context.kafkaBrokers(), workflowClient, jdbcTemplate);
  }

  @AfterEach
  void closeTopics() {
    settledExchange.close();
    orderTopic.close();
    watchTopic.close();
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  @Test
  void shouldAskVenueServiceForTheCreditOfACompletedSweep() {
    // given
    var created = sweepRequested();

    // when
    helper.publishSweepCompleted(created);

    // then
    assertThat(watchTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), WatchDepositCommand.class))
      .containsExactly(watchRequest(created.exchangeId(), com.cryptoswap.venue.api.model.Asset.BTC,
        SOME_SWEEP_HASH));
  }

  @Test
  void shouldRecordTheSweepInTheLedgerOnceTheVenueCreditedIt() {
    // given
    var created = creditRequested();

    // when
    helper.publishCredited(created);

    // then
    assertThat(postingTopic.await(sweepPostingOf(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(sweepPosting(created.exchangeId(), Asset.BTC, "0.5", Asset.BTC, "0.0001"));
  }

  @Test
  void shouldBeExchangingAndAskForTheFirstVenueOrderOnceSweptCreditedAndRecorded() {
    // given
    var created = creditRequested();
    helper.publishCredited(created);
    postingTopic.await(sweepPostingOf(created), 1, PATIENCE);

    // when
    helper.publishSweepPosted(created);

    // then
    assertThat(orderTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), PlaceVenueOrderCommand.class))
      .containsExactly(placeOrderCommand(created.exchangeId(), 1, "0.5"));
    assertThat(helper.workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    assertThat(exchangeServiceClient.exchange(created.exchangeId())).isEqualTo(exchangingExchangeResponse(
      created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, false));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        exchangingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldAnswerDelayedAndAskForNoCreditWhenTheSweepFails() {
    // given
    var created = sweepRequested();

    // when
    helper.publishSweepFailed(created);

    // then
    helper.awaitAnswer(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, true));
    settledExchange.await(created, PATIENCE);
    assertThat(watchTopic.readToEnd(keyedBy(created))).isEmpty();
  }

  @Test
  void shouldAnswerDelayedAndRequestNoSweepWhenVenueServiceRefusesTheFundingAddressRead() {
    // given
    givenEveryCheckPasses();
    venueService.stubFundingAddressBody(com.cryptoswap.venue.api.model.Asset.BTC, 400, "");
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);

    // when
    helper.publishDecision(created, Decision.PROCEED);

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .isEqualTo(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH,
        true)));
    settledExchange.await(created, PATIENCE);
    assertThat(helper.workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    assertThat(transferTopic.readToEnd(keyedBy(created))).isEmpty();
    assertThat(venueService.fundingAddressQueries(com.cryptoswap.venue.api.model.Asset.BTC)).isEqualTo(1);
  }

  @Test
  void shouldAskForTheCreditAndTheSweepPostingOnceWhenResultsAreRedelivered() {
    // given
    var created = creditRequested();
    helper.publishCredited(created);
    helper.publishSweepCompleted(created);

    // when
    helper.publishCredited(created);

    // then
    settledExchange.await(created, PATIENCE);
    assertThat(watchTopic.readToEnd(keyedBy(created))).hasSize(1);
    assertThat(postingTopic.readToEnd(sweepPostingOf(created))).hasSize(1);
  }

  private ExchangeResponse sweepRequested() {
    givenEveryCheckPasses();
    givenTheVenueGivesItsFundingAddress();
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    transferTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  private ExchangeResponse creditRequested() {
    var created = sweepRequested();
    helper.publishSweepCompleted(created);
    watchTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  private java.util.function.Predicate<org.apache.kafka.clients.consumer.ConsumerRecord<String, String>> sweepPostingOf(
    ExchangeResponse created) {
    var reference = sweepPostingReference(created.exchangeId());
    return record -> keyedBy(created).test(record)
      && objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference().equals(reference);
  }
}
