package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.transferSettled;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.unassignedDepositNotification;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.DEPOSIT_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.FAILURE_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETURN_HASH;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.UNASSIGNED_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingCompleted;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.depositPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.dropPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnFeePostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnPostingTriggered;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.returnTriggered;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.unassigneddeposit.UnassignedDepositRepository;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.writeoff.WriteOffRepository;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingOutcome;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.RefusalReason;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

class UnassignedDepositConsumersIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  private static final String KEY = UnassignedDeposit.keyOf(SOME_TRANSFER_ID, UNASSIGNED_ADDRESS);
  private static final Instant SOME_TIME = Instant.parse("2026-12-03T09:00:00Z");
  private static final Duration QUIET = Duration.ofSeconds(3);
  private static final BigDecimal RETURN_FEE = new BigDecimal("0.00004");

  private final String kafkaBrokers;
  private final EventRouting routing;
  private final UnassignedDepositRepository deposits;
  private final WriteOffRepository writeOffs;
  private final JdbcTemplate jdbcTemplate;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;

  @Autowired
  UnassignedDepositConsumersIntegrationTest(ObjectMapper objectMapper, Environment environment, EventRouting routing,
    UnassignedDepositRepository deposits, WriteOffRepository writeOffs, JdbcTemplate jdbcTemplate,
    MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.routing = routing;
    this.deposits = deposits;
    this.writeOffs = writeOffs;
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
    // given
    send("deposit-notification", notification(1));
    await().atMost(PATIENCE).until(() -> statusOf(KEY) == UnassignedDeposit.Status.CONFIRMING);

    // when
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
    send("transfer-result", transferSettled(returnCommand(deposit.returnReference(), TransferPurpose.RETURN_DEPOSIT),
      TransferOutcome.COMPLETED, RETURN_HASH, RETURN_FEE, AssetCode.BTC, null, SOME_TIME));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.RETURN_POSTING_TRIGGERED));
  }

  @Test
  void shouldFailAReturnWithItsReason() {
    // given
    var deposit = deposits.save(returnTriggered());

    // when
    send("transfer-result", transferSettled(returnCommand(deposit.returnReference(), TransferPurpose.RETURN_DEPOSIT),
      TransferOutcome.FAILED, null, null, null, FAILURE_REASON, SOME_TIME));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.RETURN_FAILED));
  }

  @Test
  void shouldPublishTheMirrorOfADepositDroppedAfterItsPosting() {
    // given
    var transferId = "transfer-" + UUID.randomUUID();
    var deposit = deposits.save(depositPostingCompleted(transferId, UNASSIGNED_ADDRESS, DEPOSIT_AMOUNT));

    // when
    send("deposit-dropped-notification", dropOf(transferId));

    // then
    assertThat(awaitPosting(deposit.dropPostingReference())).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, UNASSIGNED_ADDRESS, deposit.dropPostingReference(),
        UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.01"))));
  }

  @Test
  void shouldRecordOnePendingWriteOffForADepositDroppedAfterItsReturnWentOut() {
    // given
    jdbcTemplate.update("delete from exchange_write_off where origin = ?", KEY + ":DROPPED");
    var deposit = deposits.save(returnPostingTriggered());

    // when
    send("deposit-dropped-notification", dropOf(SOME_TRANSFER_ID));
    send("deposit-dropped-notification", dropOf(SOME_TRANSFER_ID));

    // then
    var writeOff = await().atMost(PATIENCE).until(() -> writeOffs.findByOrigin(KEY + ":DROPPED"),
      Optional::isPresent).orElseThrow();
    assertThat(List.of(writeOff.getCurrentState(), writeOff.depositAddress(), writeOff.amount().asset(),
      writeOff.creditedAccount())).isEqualTo(List.of(WriteOff.Status.PENDING, UNASSIGNED_ADDRESS,
        deposit.amount().asset(), LedgerAccount.CUSTODY));
    assertThat(writeOff.amount().value()).isEqualByComparingTo(deposit.amount().value());
    assertThat(writeOff.exchangeId()).isNull();
    assertThat(jdbcTemplate.queryForObject("select count(*) from exchange_write_off where origin = ?", Integer.class,
      KEY + ":DROPPED")).isEqualTo(1);
  }

  @Test
  void shouldPublishTheMirrorOnceAnInFlightPostingOfADroppedDepositIsPosted() {
    // given
    var transferId = "transfer-" + UUID.randomUUID();
    var deposit = deposits.save(depositPostingTriggered(transferId));
    send("deposit-dropped-notification", dropOf(transferId));
    await().atMost(PATIENCE).until(() -> deposits.findByKey(deposit.key()).map(UnassignedDeposit::droppedAt)
      .isPresent());

    // when
    send("posting-result", new PostingProcessedEvent(null, UNASSIGNED_ADDRESS, deposit.depositPostingReference(),
      PostingOutcome.POSTED, UUID.randomUUID(), null));

    // then
    assertThat(awaitPosting(deposit.dropPostingReference())).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, UNASSIGNED_ADDRESS, deposit.dropPostingReference(),
        UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.01"))));
  }

  @Test
  void shouldCompleteTheMirrorPostingOfADroppedDeposit() {
    // given
    var deposit = deposits.save(dropPostingTriggered());

    // when
    send("posting-result", new PostingProcessedEvent(null, UNASSIGNED_ADDRESS, deposit.dropPostingReference(),
      PostingOutcome.POSTED, UUID.randomUUID(), null));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(statusOf(KEY))
      .isEqualTo(UnassignedDeposit.Status.DROP_POSTING_COMPLETED));
  }

  @Test
  void shouldPublishTheFeePostingOfAReturnThatFailedAfterItWasSent() {
    // given
    var deposit = deposits.save(returnTriggered("transfer-" + UUID.randomUUID()));
    var reference = deposit.key() + ":RETURN_FEE_POSTING_TRIGGERED:1";

    // when
    send("transfer-result", transferSettled(returnCommand(deposit.returnReference(), TransferPurpose.RETURN_DEPOSIT),
      TransferOutcome.FAILED, RETURN_HASH, RETURN_FEE, AssetCode.BTC, FAILURE_REASON, SOME_TIME));

    // then
    assertThat(awaitPosting(reference)).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, UNASSIGNED_ADDRESS, reference,
        UnassignedDeposit.DEPOSIT_RETURN_FAILED, List.of(
          debit(Account.NETWORK_FEES, Asset.BTC, "0.00004"),
          credit(Account.CUSTODY, Asset.BTC, "0.00004"))));
  }

  @Test
  void shouldEndARefusedFeePostingWithoutDeadLetteringIt() {
    // given
    var deposit = deposits.save(returnFeePostingTriggered());
    var topic = routing.inbound().get("posting-result");
    var before = deadLettersCounted(topic);

    // when
    send("posting-result", new PostingProcessedEvent(null, UNASSIGNED_ADDRESS, deposit.returnFeePostingReference(),
      PostingOutcome.REFUSED, null, RefusalReason.UNBALANCED));

    // then
    await().during(QUIET).atMost(QUIET.plus(PATIENCE)).untilAsserted(() -> {
      assertThat(deadLettersCounted(topic)).isEqualTo(before);
      assertThat(statusOf(KEY)).isEqualTo(UnassignedDeposit.Status.RETURN_FEE_POSTING_FAILED);
    });
  }

  @Test
  void shouldSkipATransferResultOfAnotherPurposeWithoutDeadLetteringIt() {
    // given
    deposits.save(returnTriggered());
    var topic = routing.inbound().get("transfer-result");
    var before = deadLettersCounted(topic);

    // when
    send("transfer-result", transferSettled(returnCommand(KEY + ":RETURN_TRIGGERED:1", TransferPurpose.REFUND),
      TransferOutcome.COMPLETED, RETURN_HASH, RETURN_FEE, AssetCode.BTC, null, SOME_TIME));

    // then
    await().during(QUIET).atMost(QUIET.plus(PATIENCE)).untilAsserted(() -> {
      assertThat(deadLettersCounted(topic)).isEqualTo(before);
      assertThat(statusOf(KEY)).isEqualTo(UnassignedDeposit.Status.RETURN_TRIGGERED);
    });
  }

  @Test
  void shouldDeadLetterACompletedReturnWithoutAHashAndCountIt() {
    // given
    deposits.save(returnTriggered());
    var topic = routing.inbound().get("transfer-result");
    var before = deadLettersCounted(topic);

    // when
    send("transfer-result", transferSettled(returnCommand(KEY + ":RETURN_TRIGGERED:1", TransferPurpose.RETURN_DEPOSIT),
      TransferOutcome.COMPLETED, null, null, null, null, SOME_TIME));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted(topic)).isEqualTo(before + 1));
    assertThat(statusOf(KEY)).isEqualTo(UnassignedDeposit.Status.RETURN_TRIGGERED);
  }

  @Test
  void shouldDeadLetterATransferResultThatIsNotJson() {
    // given
    var topic = routing.inbound().get("transfer-result");
    var key = UUID.randomUUID().toString();

    // when
    try (var deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX)) {
      producer.send(topic, key, "not json");

      // then
      assertThat(deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE)).hasSize(1);
    }
  }

  @Test
  void shouldDeadLetterAReturnResultNamingNoDepositWithoutRetryingAndCountIt() {
    // given
    var topic = routing.inbound().get("transfer-result");
    var reference = UnassignedDeposit.keyOf("transfer-nobody-holds", UNASSIGNED_ADDRESS) + ":RETURN_TRIGGERED:1";
    var before = deadLettersCounted(topic);

    // when
    try (var deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX)) {
      send("transfer-result", transferSettled(returnCommand(reference, TransferPurpose.RETURN_DEPOSIT),
        TransferOutcome.COMPLETED, RETURN_HASH, RETURN_FEE, AssetCode.BTC, null, SOME_TIME));

      // then
      assertThat(deadLetters.await(record -> record.value().contains(reference), 1, PATIENCE)).hasSize(1);
    }
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted(topic)).isEqualTo(before + 1));
  }

  private static DepositNotification notification(int confirmations) {
    return unassignedDepositNotification(UNASSIGNED_ADDRESS, SOME_TRANSFER_ID, SOME_TRANSACTION_HASH, confirmations,
      AssetCode.BTC, "0.01", SOME_TIME);
  }

  private static DepositDroppedNotification dropOf(String transferId) {
    return new DepositDroppedNotification(null, UNASSIGNED_ADDRESS, transferId, SOME_TRANSACTION_HASH, AssetCode.BTC,
      new BigDecimal("0.01"), SOME_TIME);
  }

  private PostingRequestedEvent awaitPosting(String reference) {
    try (var postings = new KafkaTestTopic(kafkaBrokers, routing.outputFor(PostingRequestedEvent.class)
      .destination())) {
      var found = postings.await(record -> UNASSIGNED_ADDRESS.equals(record.key())
        && record.value().contains(reference), 1, PATIENCE);
      return objectMapper.readValue(found.getFirst().value(), PostingRequestedEvent.class);
    }
  }

  private static RequestTransferCommand returnCommand(String reference, TransferPurpose purpose) {
    return requestTransferCommandBuilder().idempotencyReference(reference).purpose(purpose).exchangeId(null)
      .asset(AssetCode.BTC).amount(new BigDecimal("0.00995")).destinationAddress(RETURN_ADDRESS)
      .depositTransferId(SOME_TRANSFER_ID).depositAddress(UNASSIGNED_ADDRESS).build();
  }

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
