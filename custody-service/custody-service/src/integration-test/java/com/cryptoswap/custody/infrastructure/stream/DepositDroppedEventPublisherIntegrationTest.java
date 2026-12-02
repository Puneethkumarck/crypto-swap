package com.cryptoswap.custody.infrastructure.stream;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_DEPOSIT_PUBLIC_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.events.DepositDropped;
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
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

class DepositDroppedEventPublisherIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WAIT = Duration.ofSeconds(20);

  private final EventPublisher<DepositDropped> publisher;
  private final TransactionTemplate transaction;
  private final KafkaConnectionDetails kafka;
  private final String topic;
  private KafkaTopicReader topicReader;

  @Autowired
  DepositDroppedEventPublisherIntegrationTest(ObjectMapper objectMapper, EventPublisher<DepositDropped> publisher,
    TransactionTemplate transaction, KafkaConnectionDetails kafka,
    @Value("${application.event-routing.outbound.DepositDroppedNotification.destination}") String topic) {
    super(objectMapper);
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
  void shouldSendACommittedDropToItsContractsTopicKeyedByItsExchange() {
    // given
    var exchangeId = UUID.randomUUID();
    var event = new DepositDropped(SOME_DEPOSIT_PUBLIC_ID, exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID,
      SOME_TX_HASH, CryptoAmount.of("0.5", Asset.ETH), CONFIRMED_AT);

    // when
    transaction.executeWithoutResult(status -> publisher.publish(event));

    // then
    var records = topicReader.read(1, WAIT);
    assertThat(records).singleElement().satisfies(record -> {
      assertThat(record.topic()).isEqualTo(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS);
      assertThat(record.key()).isEqualTo(exchangeId.toString());
      assertThat(objectMapper.readValue(record.value(), DepositDroppedNotification.class)).isEqualTo(
        new DepositDroppedNotification(exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, AssetCode.ETH,
          new BigDecimal("0.5"), CONFIRMED_AT));
    });
  }

  @Test
  void shouldKeyTheDropOfADepositNoExchangeHoldsByItsAddress() {
    // given
    var event = new DepositDropped(SOME_DEPOSIT_PUBLIC_ID, null, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH,
      CryptoAmount.of("0.5", Asset.ETH), CONFIRMED_AT);

    // when
    transaction.executeWithoutResult(status -> publisher.publish(event));

    // then
    var records = topicReader.read(1, WAIT);
    assertThat(records).singleElement().satisfies(record -> assertThat(record.key()).isEqualTo(SOME_ETH_ADDRESS));
  }

  @Test
  void shouldRefuseToPublishOutsideATransaction() {
    // given
    var event = new DepositDropped(SOME_DEPOSIT_PUBLIC_ID, null, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH,
      CryptoAmount.of("0.5", Asset.ETH), CONFIRMED_AT);

    // when / then
    assertThatThrownBy(() -> publisher.publish(event)).isInstanceOf(IllegalTransactionStateException.class);
  }
}
