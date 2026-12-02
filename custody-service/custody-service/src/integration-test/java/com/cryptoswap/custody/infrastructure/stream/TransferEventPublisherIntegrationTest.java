package com.cryptoswap.custody.infrastructure.stream;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.CONFIRMED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLED_AT;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SETTLE_CLOCK;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_REFUSAL;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.completedTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.newTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.requestTransferBuilder;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.returnRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.custody.domain.EventPublisher;
import com.cryptoswap.custody.domain.transfer.model.events.TransferSettled;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.fixtures.DepositFixtures;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

// A transfer's result goes through the outbox to the transfer result topic once the transaction
// that settles the transfer commits, keyed by the Exchange ID, or by the Deposit Address of a
// returned deposit no Exchange holds (ADR-0014).
class TransferEventPublisherIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WAIT = Duration.ofSeconds(20);

  private final EventPublisher<TransferSettled> publisher;
  private final TransactionTemplate transaction;
  private final String bootstrapServers;
  private final String topic;
  private KafkaTopicReader topicReader;

  @Autowired
  TransferEventPublisherIntegrationTest(ObjectMapper objectMapper, EventPublisher<TransferSettled> publisher,
    TransactionTemplate transaction, KafkaConnectionDetails kafka,
    @Value("${application.event-routing.outbound.TransferSettledEvent.destination}") String topic) {
    super(objectMapper);
    this.publisher = publisher;
    this.transaction = transaction;
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.topic = topic;
  }

  @BeforeEach
  void openReader() {
    topicReader = new KafkaTopicReader(bootstrapServers, topic);
  }

  @AfterEach
  void closeReader() {
    topicReader.close();
  }

  @Test
  void shouldSendACommittedResultKeyedByItsExchange() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = requestTransferBuilder().exchangeId(exchangeId).build();
    var transfer = completedTransfer(request);
    var expected = new TransferSettledEvent(transfer.publicId(), request.idempotencyReference(),
      TransferPurpose.SWEEP_TO_VENUE, exchangeId, AssetCode.ETH, new BigDecimal("0.5"), VENUE_ADDRESS, null, null,
      TransferOutcome.COMPLETED, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, new BigDecimal("0.00042"), AssetCode.ETH,
      null, CONFIRMED_AT);

    // when
    transaction.executeWithoutResult(status -> publisher.publish(TransferSettled.of(transfer)));

    // then
    var records = topicReader.read(1, WAIT);
    assertThat(records).singleElement().satisfies(record -> {
      assertThat(record.key()).isEqualTo(exchangeId.toString());
      assertThat(objectMapper.readValue(record.value(), TransferSettledEvent.class)).isEqualTo(expected);
    });
  }

  @Test
  void shouldKeyTheResultOfAReturnNoExchangeHeldByItsDepositAddress() {
    // given
    var result = newTransfer(returnRequest(SOME_ETH_ADDRESS, VENUE_ADDRESS)).fail(SOME_REFUSAL, SETTLE_CLOCK);
    var event = (TransferSettled) Objects.requireNonNull(result.event());
    var expected = new TransferSettledEvent(result.transfer().publicId(),
      "return-" + DepositFixtures.SOME_TRANSFER_ID, TransferPurpose.RETURN_DEPOSIT, null, AssetCode.ETH,
      new BigDecimal("0.4"), VENUE_ADDRESS, DepositFixtures.SOME_TRANSFER_ID, SOME_ETH_ADDRESS,
      TransferOutcome.FAILED, null, null, null, null, SOME_REFUSAL, SETTLED_AT);

    // when
    transaction.executeWithoutResult(status -> publisher.publish(event));

    // then
    var records = topicReader.read(1, WAIT);
    assertThat(records).singleElement().satisfies(record -> {
      assertThat(record.key()).isEqualTo(SOME_ETH_ADDRESS);
      assertThat(objectMapper.readValue(record.value(), TransferSettledEvent.class)).isEqualTo(expected);
    });
  }

  @Test
  void shouldSendNothingWhenTheTransactionRollsBack() {
    // given
    var event = TransferSettled.of(completedTransfer(requestTransferBuilder().exchangeId(UUID.randomUUID()).build()));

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
    var event = TransferSettled.of(completedTransfer(requestTransferBuilder().exchangeId(UUID.randomUUID()).build()));

    // when / then
    assertThatThrownBy(() -> publisher.publish(event)).isInstanceOf(IllegalTransactionStateException.class);
  }
}
