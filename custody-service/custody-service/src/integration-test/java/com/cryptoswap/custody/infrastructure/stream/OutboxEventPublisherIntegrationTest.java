package com.cryptoswap.custody.infrastructure.stream;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.FIRST_SEEN_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_DEPOSIT_PUBLIC_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.events.DepositNotified;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.KafkaTopicReader;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.cloud.stream.binder.BinderFactory;
import org.springframework.cloud.stream.binder.ExtendedPropertiesBinder;
import org.springframework.cloud.stream.binder.kafka.properties.KafkaConsumerProperties;
import org.springframework.cloud.stream.binder.kafka.properties.KafkaProducerProperties;
import org.springframework.messaging.MessageChannel;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

class OutboxEventPublisherIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WAIT = Duration.ofSeconds(20);

  private final EventPublisher<DepositNotified> publisher;
  private final TransactionTemplate transaction;
  private final KafkaConnectionDetails kafka;
  private final String topic;
  private final BinderFactory binderFactory;
  private KafkaTopicReader topicReader;

  @Autowired
  OutboxEventPublisherIntegrationTest(ObjectMapper objectMapper, EventPublisher<DepositNotified> publisher,
    TransactionTemplate transaction, KafkaConnectionDetails kafka,
    @Value("${application.event-routing.outbound.DepositNotification.destination}") String topic,
    BinderFactory binderFactory) {
    super(objectMapper);
    this.binderFactory = binderFactory;
    this.publisher = publisher;
    this.transaction = transaction;
    this.kafka = kafka;
    this.topic = topic;
  }

  @BeforeEach
  void openReader() {
    topicReader = new KafkaTopicReader(String.join(",", kafka.getBootstrapServers()), topic);
  }

  @AfterEach
  void closeReader() {
    topicReader.close();
  }

  @Test
  void shouldSendACommittedNotificationToTheTopicKeyedByItsExchange() {
    // given
    var exchangeId = UUID.randomUUID();
    var event = new DepositNotified(SOME_DEPOSIT_PUBLIC_ID, exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, 2,
      CryptoAmount.of("0.5", Asset.ETH), FIRST_SEEN_AT);

    // when
    transaction.executeWithoutResult(status -> publisher.publish(event));

    // then
    var records = topicReader.read(1, WAIT);
    assertThat(records).singleElement().satisfies(record -> {
      assertThat(record.key()).isEqualTo(exchangeId.toString());
      assertThat(objectMapper.readValue(record.value(), DepositNotification.class)).isEqualTo(
        new DepositNotification(exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 2, AssetCode.ETH,
          new BigDecimal("0.5"), FIRST_SEEN_AT));
    });
  }

  @Test
  void shouldWriteTheContractsFieldsOnTheWire() {
    // given
    var exchangeId = UUID.fromString("6f1c1b0e-8d0e-4a8a-9a57-3f6b1e2c4d5a");
    var event = new DepositNotified(SOME_DEPOSIT_PUBLIC_ID, exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, 2,
      CryptoAmount.of("0.000000000000000001", Asset.ETH), FIRST_SEEN_AT);
    var expected = objectMapper.readTree("""
      {"exchangeId": "6f1c1b0e-8d0e-4a8a-9a57-3f6b1e2c4d5a",
       "depositAddress": "%s",
       "transferId": "%s",
       "transactionHash": "%s",
       "confirmations": 2,
       "asset": "ETH",
       "amount": 0.000000000000000001,
       "firstSeenAt": "2026-12-01T09:00:00Z"}
      """.formatted(SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH));

    // when
    transaction.executeWithoutResult(status -> publisher.publish(event));

    // then
    var records = topicReader.read(1, WAIT);
    assertThat(records).singleElement()
      .satisfies(record -> assertThat(objectMapper.readTree(record.value())).isEqualTo(expected));
  }

  // Asks the Kafka binder itself, which lives in its own child context, for the producer settings
  // it gives the topic StreamBridge sends to.
  @Test
  @SuppressWarnings("unchecked")
  void shouldWaitForTheBrokerBeforeCountingASendAsDone() {
    // given
    var binder = (ExtendedPropertiesBinder<MessageChannel, KafkaConsumerProperties, KafkaProducerProperties>) binderFactory
      .getBinder(null, MessageChannel.class);

    // when
    var producer = binder.getExtendedProducerProperties(topic);

    // then
    assertThat(producer.isSync()).isTrue();
  }

  @Test
  void shouldSendNothingWhenTheTransactionRollsBack() {
    // given
    var event = new DepositNotified(SOME_DEPOSIT_PUBLIC_ID, UUID.randomUUID(), SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, 0,
      CryptoAmount.of("1", Asset.ETH), FIRST_SEEN_AT);

    // when
    transaction.executeWithoutResult(status -> {
      publisher.publish(event);
      status.setRollbackOnly();
    });

    // then
    assertThat(topicReader.readFor(Duration.ofSeconds(3))).isEmpty();
  }

  @Test
  void shouldRefuseToPublishOutsideATransaction() {
    // given
    var event = new DepositNotified(SOME_DEPOSIT_PUBLIC_ID, null, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 0,
      CryptoAmount.of("1", Asset.ETH), FIRST_SEEN_AT);

    // when / then
    assertThatThrownBy(() -> publisher.publish(event)).isInstanceOf(IllegalTransactionStateException.class);
  }
}
