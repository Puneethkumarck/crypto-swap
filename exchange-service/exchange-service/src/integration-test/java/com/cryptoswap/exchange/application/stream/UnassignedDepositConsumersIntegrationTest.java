package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FAILURE_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositRepository;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.ledger.api.model.PostingOutcome;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

// Drives the deposit notification, drop, Posting result and transfer result bindings through a real broker for
// deposits to an address no Exchange held (#44), playing custody-service and ledger-service on their topics. Each
// test starts with no unassigned deposit.
class UnassignedDepositConsumersIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
  private static final Instant SOME_TIME = Instant.parse("2026-12-03T09:00:00Z");

  private final String kafkaBrokers;
  private final EventRouting routing;
  private final UnassignedDepositRepository deposits;
  private final JdbcTemplate jdbcTemplate;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;

  @Autowired
  UnassignedDepositConsumersIntegrationTest(ObjectMapper objectMapper, Environment environment, EventRouting routing,
    UnassignedDepositRepository deposits, JdbcTemplate jdbcTemplate, MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.routing = routing;
    this.deposits = deposits;
    this.jdbcTemplate = jdbcTemplate;
    this.meterRegistry = meterRegistry;
  }

  @BeforeEach
  void open() {
    jdbcTemplate.update("delete from exchange_unassigned_deposit");
    producer = new KafkaTestProducer(kafkaBrokers);
  }

  @AfterEach
  void close() {
    producer.close();
    jdbcTemplate.update("delete from exchange_unassigned_deposit");
  }

  @Test
  void shouldKeepADepositNoExchangeHeldAndRequestItsPostingOnceConfirmed() {
    // when
    send("deposit-notification", notification(1));
    await().atMost(PATIENCE).until(() -> statusOf(KEY) == UnassignedDeposit.Status.CONFIRMING);
    send("deposit-notification", notification(2));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.DEPOSIT_POSTING_TRIGGERED));
  }

  @Test
  void shouldDropADepositNoExchangeHeld() {
    // when
    send("deposit-dropped-notification", new DepositDroppedNotification(null, UNASSIGNED_ADDRESS, SOME_TRANSFER_ID,
      SOME_TRANSACTION_HASH, AssetCode.BTC, new BigDecimal("0.01"), SOME_TIME));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.DROPPED));
  }

  @Test
  void shouldApplyAPostingResultKeyedByTheDepositAddress() {
    // given
    var deposit = deposits.save(depositPostingTriggered());

    // when
    send("posting-result", new PostingProcessedEvent(null, UNASSIGNED_ADDRESS, deposit.depositPostingReference(),
      PostingOutcome.POSTED, UUID.randomUUID(), null));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.DEPOSIT_POSTING_COMPLETED));
  }

  @Test
  void shouldDeadLetterAPostingResultWithNeitherIdAndCountIt() {
    // given
    var topic = routing.inbound().get("posting-result");
    var key = UUID.randomUUID().toString();
    var before = deadLettersCounted(topic);

    // when
    try (var deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX)) {
      producer.send(topic, key, objectMapper.writeValueAsString(new PostingProcessedEvent(null, null, KEY,
        PostingOutcome.POSTED, UUID.randomUUID(), null)));

      // then
      assertThat(deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE)).hasSize(1);
    }
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted(topic)).isEqualTo(before + 1));
  }

  @Test
  void shouldCompleteAReturnAndRequestItsPosting() {
    // given
    var deposit = deposits.save(returnTriggered());

    // when
    send("transfer-result", transferResult(deposit.returnReference(), TransferPurpose.RETURN_DEPOSIT,
      TransferOutcome.COMPLETED, RETURN_HASH, null));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED));
  }

  @Test
  void shouldFailAReturnWithItsReason() {
    // given
    var deposit = deposits.save(returnTriggered());

    // when
    send("transfer-result", transferResult(deposit.returnReference(), TransferPurpose.RETURN_DEPOSIT,
      TransferOutcome.FAILED, null, FAILURE_REASON));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.RETURN_FAILED));
  }

  @Test
  void shouldSkipATransferResultOfAnotherKindAndDeadLetterAnUnusableOne() {
    // given
    var deposit = deposits.save(returnTriggered());
    var topic = routing.inbound().get("transfer-result");
    var before = deadLettersCounted(topic);

    // when
    try (var deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX)) {
      send("transfer-result", transferResult(deposit.returnReference(), TransferPurpose.REFUND,
        TransferOutcome.COMPLETED, RETURN_HASH, null));
      send("transfer-result", transferResult(deposit.returnReference(), TransferPurpose.RETURN_DEPOSIT,
        TransferOutcome.COMPLETED, null, null));
      producer.send(topic, UNASSIGNED_ADDRESS, "not json");

      // then
      assertThat(deadLetters.await(record -> UNASSIGNED_ADDRESS.equals(record.key()), 2, PATIENCE)).hasSize(2);
    }
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted(topic)).isEqualTo(before + 2));
    assertThat(statusOf(KEY)).isEqualTo(UnassignedDeposit.Status.RETURN_TRIGGERED);
  }

  @Test
  void shouldDeadLetterAReturnResultNamingNoDepositWithoutRetryingAndCountIt() {
    // given
    var topic = routing.inbound().get("transfer-result");
    var reference = UnassignedDeposit.keyOf("transfer-nobody-holds", UNASSIGNED_ADDRESS) + ":RETURN_TRIGGERED:1";
    var before = deadLettersCounted(topic);

    // when
    try (var deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX)) {
      send("transfer-result", transferResult(reference, TransferPurpose.RETURN_DEPOSIT, TransferOutcome.COMPLETED,
        RETURN_HASH, null));

      // then
      assertThat(deadLetters.await(record -> record.value().contains(reference), 1, PATIENCE)).hasSize(1);
    }
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted(topic)).isEqualTo(before + 1));
  }

  private DepositNotification notification(int confirmations) {
    return new DepositNotification(null, UNASSIGNED_ADDRESS, SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, confirmations,
      AssetCode.BTC, new BigDecimal("0.01"), SOME_TIME);
  }

  private static TransferSettledEvent transferResult(String reference, TransferPurpose purpose,
    TransferOutcome outcome, @Nullable String hash, @Nullable String failureReason) {
    return new TransferSettledEvent(UUID.randomUUID(), reference, purpose, null, AssetCode.BTC,
      new BigDecimal("0.00995"), RETURN_ADDRESS, SOME_TRANSFER_ID, UNASSIGNED_ADDRESS, outcome, null, hash,
      hash == null ? null : new BigDecimal("0.00004"), hash == null ? null : AssetCode.BTC, failureReason, SOME_TIME);
  }

  // custody-service and ledger-service key a record with no Exchange by its Deposit Address (ADR-0014).
  private void send(String inbound, Object record) {
    producer.send(routing.inbound().get(inbound), UNASSIGNED_ADDRESS, objectMapper.writeValueAsString(record));
  }

  private UnassignedDeposit.@Nullable Status statusOf(String key) {
    return deposits.findByKey(key).map(UnassignedDeposit::getCurrentState).orElse(null);
  }

  private double deadLettersCounted(String topic) {
    return meterRegistry.counter(DeadLetterConsumer.METRIC, "queue", topic + EventRouting.DEAD_LETTER_SUFFIX)
      .count();
  }
}
