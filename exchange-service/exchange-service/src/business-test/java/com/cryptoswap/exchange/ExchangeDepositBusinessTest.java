package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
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

// A Guest's 0.5 BTC deposit, played as custody-service publishes it on its deposit notification topic, moves the
// Exchange to Confirming. The test reads only what a consumer of exchange-service can: its public API, through
// exchange-service-client, and its Status topic. A BTC deposit needs the 2 confirmations the service ships with.
class ExchangeDepositBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  // Long enough for a record published after the last one awaited to reach the Status topic.
  private static final Duration QUIET = Duration.ofSeconds(5);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final String kafkaBrokers;

  private KafkaTestProducer custody;
  private KafkaTestTopic statusTopic;

  @Autowired
  ExchangeDepositBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
  }

  @BeforeEach
  void openTopics() {
    custody = new KafkaTestProducer(kafkaBrokers);
    statusTopic = new KafkaTestTopic(kafkaBrokers, ExchangeTopics.STATUS_NOTIFICATIONS);
  }

  @AfterEach
  void closeTopics() {
    statusTopic.close();
    custody.close();
  }

  @Test
  void shouldAnswerConfirmingWithTheDepositAndPublishTheStatusChange() {
    // given
    var created = createdWithRunningWorkflow();

    // when
    publish(depositNotification(created.exchangeId(), 0));

    // then
    awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 0));
    assertThat(statusChanges(statusTopic.await(keyedBy(created), 1, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
  }

  @Test
  void shouldAnswerTheConfirmationsReachedOnceTheDepositHasThemAndStopWaiting() {
    // given
    var created = createdWithRunningWorkflow();
    publish(depositNotification(created.exchangeId(), 1));
    awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 1));

    // when
    publish(depositNotification(created.exchangeId(), 2));

    // then
    awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 2));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
    assertThat(statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
  }

  // custody-service publishes at least once, so a notification can arrive twice. The next notification of the same
  // Exchange is on the same partition, so once it is applied the redelivered one has been consumed before it.
  @Test
  void shouldApplyARedeliveredNotificationOnce() {
    // given
    var created = createdWithRunningWorkflow();
    var notification = depositNotification(created.exchangeId(), 0);
    publish(notification);
    awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 0));
    publish(notification);

    // when
    publish(depositNotification(created.exchangeId(), 1));

    // then
    awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 1));
    assertThat(statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirming(created));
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

  // custody-service keys a notification by its Exchange ID.
  private void publish(DepositNotification notification) {
    custody.send(CustodyTopics.DEPOSIT_NOTIFICATIONS, String.valueOf(notification.exchangeId()),
      objectMapper.writeValueAsString(notification));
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

  // When the change happened is the service's own clock; the comparisons leave it out.
  private static ExchangeStatusChangedEvent confirming(ExchangeResponse created) {
    return confirmingStatusChanged(created.exchangeId(), Instant.EPOCH);
  }

  private WorkflowExecutionStatus workflowStatus(UUID exchangeId) {
    return workflowClient.newUntypedWorkflowStub(exchangeId.toString()).describe().getStatus();
  }
}
