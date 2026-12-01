package com.cryptoswap.ledger.application.stream.posting;

import static com.cryptoswap.ledger.api.model.PostingFixtures.postingRequestedEventBuilder;
import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_REQUESTS;
import static com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_REQUESTS_DLQ;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockingDetails;

import com.cryptoswap.ledger.domain.exceptions.DuplicateReferenceException;
import com.cryptoswap.ledger.domain.posting.PostingCommandHandler;
import com.cryptoswap.ledger.domain.posting.model.core.PostingRequest;
import com.cryptoswap.ledger.test.FullContextIntegrationTest;
import com.cryptoswap.ledger.test.kafka.KafkaTestClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// The consumer through the real Kafka binder: a fault that can succeed is tried three times, then dead-lettered; a
// request that can never succeed is dead-lettered on its first try.
class PostingRequestedConsumerRetryIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WAIT = Duration.ofSeconds(60);

  @MockitoSpyBean
  private PostingCommandHandler handler;

  private final KafkaTestClient kafka;

  @Autowired
  PostingRequestedConsumerRetryIntegrationTest(ObjectMapper objectMapper, KafkaConnectionDetails kafkaConnection) {
    super(objectMapper);
    this.kafka = new KafkaTestClient(String.join(",", kafkaConnection.getBootstrapServers()), objectMapper);
  }

  @AfterEach
  void closeKafka() {
    kafka.close();
  }

  @Test
  void shouldTryARetryableFaultThreeTimesThenDeadLetterIt() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = postingRequestedEventBuilder().exchangeId(exchangeId).reference("retry:" + exchangeId).build();
    doThrow(new CannotAcquireLockException("deadlock")).when(handler).handle(argThat(isFor(exchangeId)));

    // when
    kafka.send(POSTING_REQUESTS, exchangeId.toString(), request);

    // then
    await().atMost(WAIT).until(() -> kafka.records(POSTING_REQUESTS_DLQ, exchangeId.toString()).size() == 1);
    assertThat(attempts(exchangeId)).isEqualTo(3);
  }

  @Test
  void shouldDeadLetterAFaultThatCanNeverSucceedOnItsFirstTry() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = postingRequestedEventBuilder().exchangeId(exchangeId).reference("broken:" + exchangeId).build();
    doThrow(new IllegalArgumentException("bad data")).when(handler).handle(argThat(isFor(exchangeId)));

    // when
    kafka.send(POSTING_REQUESTS, exchangeId.toString(), request);

    // then
    await().atMost(WAIT).until(() -> kafka.records(POSTING_REQUESTS_DLQ, exchangeId.toString()).size() == 1);
    assertThat(attempts(exchangeId)).isEqualTo(1);
  }

  @Test
  void shouldPostARequestWhoseRetryableFaultClears() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = postingRequestedEventBuilder().exchangeId(exchangeId).reference("clears:" + exchangeId).build();
    doThrow(DuplicateReferenceException.of(request.reference(), new IllegalStateException("race")))
      .doCallRealMethod().when(handler).handle(argThat(isFor(exchangeId)));

    // when
    kafka.send(POSTING_REQUESTS, exchangeId.toString(), request);

    // then
    await().atMost(WAIT).until(() -> kafka.records(
      com.cryptoswap.ledger.test.kafka.LedgerTopics.POSTING_RESULTS, exchangeId.toString()).size() == 1);
    assertThat(attempts(exchangeId)).isEqualTo(2);
    assertThat(kafka.records(POSTING_REQUESTS_DLQ, exchangeId.toString())).isEmpty();
  }

  private static org.mockito.ArgumentMatcher<PostingRequest> isFor(UUID exchangeId) {
    return request -> request != null && exchangeId.equals(request.exchangeId());
  }

  private long attempts(UUID exchangeId) {
    return mockingDetails(handler).getInvocations().stream()
      .filter(invocation -> invocation.getMethod().getName().equals("handle"))
      .filter(invocation -> invocation.getArgument(0) instanceof PostingRequest request
        && exchangeId.equals(request.exchangeId()))
      .count();
  }
}
