package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.verifyingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.verifyingExchangeResponse;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositReceivedPosting;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import io.grpc.StatusRuntimeException;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;

// A confirmed deposit is screened before anything moves (#21): exchange-service asks compliance-service on its
// request topic and ledger-service to record the deposit, and the test plays compliance-service's decision on its
// result topic, as custody-service's deposit notifications are played on theirs.
class ExchangeDepositScreeningBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  // Long enough for a record published after the last one awaited to reach the Status topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final String kafkaBrokers;
  private final String screeningRequests;
  private final String screeningResults;
  private final String postingRequests;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic postingTopic;

  @Autowired
  ExchangeDepositScreeningBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper,
    WorkflowClient workflowClient, Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.screeningRequests = routing.outputFor(DepositScreeningRequest.class).destination();
    this.screeningResults = routing.inbound().get("deposit-screening-result");
    this.postingRequests = routing.outputFor(PostingRequestedEvent.class).destination();
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(kafkaBrokers);
    statusTopic = new KafkaTestTopic(kafkaBrokers, ExchangeTopics.STATUS_NOTIFICATIONS);
    screeningTopic = new KafkaTestTopic(kafkaBrokers, screeningRequests);
    postingTopic = new KafkaTestTopic(kafkaBrokers, postingRequests);
  }

  @AfterEach
  void closeTopics() {
    postingTopic.close();
    screeningTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  @Test
  void shouldAskForScreeningAndRecordTheDepositOnceItIsConfirmed() {
    // given
    var created = createdWithRunningWorkflow();

    // when
    publishDeposit(created, 2);

    // then
    assertThat(screeningTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), DepositScreeningRequest.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(depositScreeningRequest(created.exchangeId(), created.depositAddress(), SOME_TRANSACTION_HASH,
        "0.5", com.cryptoswap.compliance.api.model.Asset.BTC));
    assertThat(postingTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(depositReceivedPosting(created.exchangeId(), "0.5", com.cryptoswap.ledger.api.model.Asset.BTC));
  }

  // custody-service publishes at least once, so the notification that confirmed the deposit can arrive again.
  @Test
  void shouldAskForScreeningAndRecordTheDepositOnceWhenTheConfirmingNotificationIsRedelivered() {
    // given
    var created = screeningRequested();

    // when
    publishDeposit(created, 2);

    // then
    assertThat(screeningTopic.readFor(keyedBy(created), QUIET)).hasSize(1);
    assertThat(postingTopic.readFor(keyedBy(created), QUIET)).hasSize(1);
  }

  @Test
  void shouldAskNothingBeforeTheDepositIsConfirmed() {
    // given
    var created = createdWithRunningWorkflow();

    // when
    publishDeposit(created, 1);

    // then
    awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 1));
    assertThat(screeningTopic.readFor(keyedBy(created), QUIET)).isEmpty();
    assertThat(postingTopic.readFor(keyedBy(created), QUIET)).isEmpty();
  }

  @Test
  void shouldStayConfirmingWhenScreeningLetsTheDepositProceed() {
    // given
    var created = screeningRequested();

    // when
    publishDecision(created, Decision.PROCEED);

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .isEqualTo(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 2));
    assertThat(statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldAnswerVerifyingWithItsReasonWhenScreeningHoldsTheDeposit() {
    // given
    var created = screeningRequested();

    // when
    publishDecision(created, Decision.HOLD);

    // then
    awaitAnswer(verifyingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH));
    assertThat(statusChanges(statusTopic.await(keyedBy(created), 2, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        verifyingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // compliance-service publishes at least once, so a decision can arrive twice.
  @Test
  void shouldApplyARedeliveredDecisionOnce() {
    // given
    var created = screeningRequested();
    publishDecision(created, Decision.HOLD);

    // when
    publishDecision(created, Decision.HOLD);

    // then
    awaitAnswer(verifyingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH));
    assertThat(statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        verifyingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  private ExchangeResponse createdWithRunningWorkflow() {
    givenEveryCheckPasses();
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST);
    await().atMost(PATIENCE).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .untilAsserted(() -> assertThat(workflowStatus(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
    return created;
  }

  // An Exchange whose deposit is confirmed and whose screening request compliance-service has received.
  private ExchangeResponse screeningRequested() {
    var created = createdWithRunningWorkflow();
    publishDeposit(created, 2);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  // custody-service keys a notification by its Exchange ID.
  private void publishDeposit(ExchangeResponse created, int confirmations) {
    otherServices.send(CustodyTopics.DEPOSIT_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(depositNotification(created.exchangeId(), confirmations)));
  }

  // compliance-service keys a decision by its Exchange ID and answers under the request's reference.
  private void publishDecision(ExchangeResponse created, Decision decision) {
    var result = new DepositScreeningDecision(created.exchangeId(),
      created.exchangeId() + ":DEPOSIT_SCREENING_TRIGGERED", decision);
    otherServices.send(screeningResults, created.exchangeId().toString(), objectMapper.writeValueAsString(result));
  }

  private void awaitAnswer(ExchangeResponse expected) {
    await().atMost(PATIENCE).untilAsserted(
      () -> assertThat(exchangeServiceClient.exchange(expected.exchangeId())).isEqualTo(expected));
  }

  private List<ExchangeStatusChangedEvent> statusChanges(List<ConsumerRecord<String, String>> records) {
    return records.stream()
      .map(record -> objectMapper.readValue(record.value(), ExchangeStatusChangedEvent.class))
      .toList();
  }

  private static Predicate<ConsumerRecord<String, String>> keyedBy(ExchangeResponse created) {
    var key = created.exchangeId().toString();
    return record -> key.equals(record.key());
  }

  private WorkflowExecutionStatus workflowStatus(UUID exchangeId) {
    return workflowClient.newUntypedWorkflowStub(exchangeId.toString()).describe().getStatus();
  }
}
