package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.expiredStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.confirmingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.expiredExchangeResponse;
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
import org.springframework.test.context.TestPropertySource;

// A Guest who sends no deposit sees the Exchange Expired once its deadline passes, and a deposit that arrives
// within the late-deposit window returns it to Confirming (#29). The deposit window is a few seconds here, so the
// Exchange Workflow's expiry timer fires on the Temporal dev server while the test waits. The test reads only what
// a consumer of exchange-service can: its public API and its Status topic.
@TestPropertySource(properties = "application.exchange.deposit-window=PT5S")
class ExchangeExpiryBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(60);

  private final ObjectMapper objectMapper;
  private final String kafkaBrokers;

  private KafkaTestProducer custody;
  private KafkaTestTopic statusTopic;

  @Autowired
  ExchangeExpiryBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, Environment environment) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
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
  void shouldAnswerExpiredAndPublishTheStatusChangeWhenNoDepositArrives() {
    // given
    var created = created();

    // when
    awaitAnswer(expiredExchangeResponse(created.exchangeId(), created.depositDeadline()));

    // then
    assertThat(statusChanges(statusTopic.await(keyedBy(created), 1, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(expiredStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldReturnAnExpiredExchangeToConfirmingOnALateDeposit() {
    // given
    var created = created();
    awaitAnswer(expiredExchangeResponse(created.exchangeId(), created.depositDeadline()));

    // when
    publish(depositNotification(created.exchangeId(), 0));

    // then
    awaitAnswer(confirmingExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, 0));
    assertThat(statusChanges(statusTopic.await(keyedBy(created), 2, PATIENCE)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(expiredStatusChanged(created.exchangeId(), Instant.EPOCH),
        confirmingStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  private ExchangeResponse created() {
    givenEveryCheckPasses();
    return exchangeServiceClient.createExchange(UUID.randomUUID().toString(), CREATE_EXCHANGE_REQUEST);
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
}
