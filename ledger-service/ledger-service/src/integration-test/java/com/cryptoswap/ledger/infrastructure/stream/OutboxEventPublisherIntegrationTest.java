package com.cryptoswap.ledger.infrastructure.stream;

import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_RESULTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.domain.EventPublisher;
import com.cryptoswap.ledger.domain.posting.model.core.PostingOutcome;
import com.cryptoswap.ledger.domain.posting.model.core.PostingResult;
import com.cryptoswap.ledger.domain.posting.model.core.RefusalReason;
import com.cryptoswap.ledger.test.FullContextIntegrationTest;
import com.cryptoswap.ledger.test.kafka.KafkaTestClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

// A result written to the outbox reaches Kafka, keyed by the Exchange ID, only once its transaction commits.
class OutboxEventPublisherIntegrationTest extends FullContextIntegrationTest {

  private final EventPublisher<PostingResult> publisher;
  private final TransactionTemplate transaction;
  private final KafkaTestClient kafka;

  @Autowired
  OutboxEventPublisherIntegrationTest(ObjectMapper objectMapper, EventPublisher<PostingResult> publisher,
    TransactionTemplate transaction, KafkaConnectionDetails kafkaConnection) {
    super(objectMapper);
    this.publisher = publisher;
    this.transaction = transaction;
    this.kafka = new KafkaTestClient(String.join(",", kafkaConnection.getBootstrapServers()), objectMapper);
  }

  @AfterEach
  void closeKafka() {
    kafka.close();
  }

  @Test
  void shouldPublishACommittedResultKeyedByTheExchangeId() {
    // given
    var exchangeId = UUID.randomUUID();
    var result = new PostingResult(exchangeId, null, "deposit", PostingOutcome.REFUSED, null, RefusalReason.UNBALANCED);

    // when
    transaction.executeWithoutResult(status -> publisher.publish(result));

    // then
    assertThat(awaitResults(exchangeId)).containsExactly(new PostingProcessedEvent(exchangeId, null, "deposit",
      com.cryptoswap.ledger.api.model.PostingOutcome.REFUSED, null,
      com.cryptoswap.ledger.api.model.RefusalReason.UNBALANCED));
  }

  @Test
  void shouldPublishAResultWithNoExchangeKeyedByTheDepositAddress() {
    // given
    var address = "bc1q" + UUID.randomUUID().toString().replace("-", "");
    var postingId = UUID.randomUUID();
    var result = new PostingResult(null, address, "unassigned", PostingOutcome.POSTED, postingId, null);

    // when
    transaction.executeWithoutResult(status -> publisher.publish(result));

    // then
    assertThat(await().atMost(Duration.ofSeconds(60)).until(
      () -> kafka.values(POSTING_RESULTS, address, PostingProcessedEvent.class), results -> !results.isEmpty()))
      .containsExactly(new PostingProcessedEvent(null, address, "unassigned",
        com.cryptoswap.ledger.api.model.PostingOutcome.POSTED, postingId, null));
  }

  @Test
  void shouldPublishNothingForARolledBackTransaction() {
    // given
    var exchangeId = UUID.randomUUID();
    var rolledBack = new PostingResult(exchangeId, null, "rolled-back", PostingOutcome.POSTED, UUID.randomUUID(), null);
    var marker = new PostingResult(exchangeId, null, "marker", PostingOutcome.POSTED, UUID.randomUUID(), null);

    // when
    transaction.executeWithoutResult(status -> {
      publisher.publish(rolledBack);
      status.setRollbackOnly();
    });
    transaction.executeWithoutResult(status -> publisher.publish(marker));

    // then
    assertThat(awaitResults(exchangeId)).extracting(PostingProcessedEvent::reference).containsExactly("marker");
  }

  @Test
  void shouldRefuseToPublishOutsideATransaction() {
    // given
    var result = new PostingResult(UUID.randomUUID(), null, "deposit", PostingOutcome.REFUSED, null,
      RefusalReason.UNBALANCED);

    // when / then
    assertThatThrownBy(() -> publisher.publish(result)).isInstanceOf(IllegalTransactionStateException.class);
  }

  private java.util.List<PostingProcessedEvent> awaitResults(UUID exchangeId) {
    return await().atMost(Duration.ofSeconds(60)).until(
      () -> kafka.values(POSTING_RESULTS, exchangeId.toString(), PostingProcessedEvent.class),
      results -> !results.isEmpty());
  }
}
