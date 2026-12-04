package com.cryptoswap.ledger.infrastructure.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.ledger.api.model.PostingOutcome;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.application.config.EventRouting;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;

@ExtendWith(MockitoExtension.class)
class LedgerOutboxHandlerTest {

  private static final UUID EXCHANGE_ID = UUID.fromString("0b6f2d1e-5a7c-4e3b-9f10-7c2a4d8e6b31");
  private static final PostingProcessedEvent RESULT = new PostingProcessedEvent(EXCHANGE_ID, null, "deposit",
    PostingOutcome.POSTED, UUID.randomUUID(), null);
  private static final EventRouting ROUTING = new EventRouting(Map.of("PostingRequestedEvent", "requests"),
    Map.of("PostingProcessedEvent", new EventRouting.Route(EventRouting.Channel.KAFKA, "results")));

  @Mock
  private StreamBridge streamBridge;

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

  @Test
  void shouldSendTheResultToItsTopicKeyedByTheExchangeId() {
    // given
    var handler = new LedgerOutboxHandler(streamBridge, ROUTING, registry);
    given(streamBridge.send(eq("results"), any(Message.class))).willReturn(true);

    // when
    handler.handle(RESULT, metadata());

    // then
    var sent = ArgumentCaptor.forClass(Message.class);
    then(streamBridge).should().send(eq("results"), sent.capture());
    assertThat(sent.getValue().getPayload()).isEqualTo(RESULT);
    assertThat(sent.getValue().getHeaders().get(KafkaHeaders.KEY)).isEqualTo(EXCHANGE_ID.toString());
  }

  @Test
  void shouldThrowWhenTheSendFailsSoTheOutboxRetries() {
    // given
    var handler = new LedgerOutboxHandler(streamBridge, ROUTING, registry);
    given(streamBridge.send(eq("results"), any(Message.class))).willReturn(false);

    // when / then
    assertThatThrownBy(() -> handler.handle(RESULT, metadata()))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Send failed for results");
  }

  @Test
  void shouldCountARecordWhoseRetriesAreExhausted() {
    // given
    var handler = new LedgerOutboxHandler(streamBridge, ROUTING, registry);
    var context = new OutboxFailureContext("record", EXCHANGE_ID.toString(), Instant.EPOCH, 6,
      new IllegalStateException("down"), "handler", true, false, Map.of(), "default");

    // when
    handler.onRetriesExhausted(RESULT, context);

    // then
    assertThat(registry.get(LedgerOutboxHandler.FAILED_RECORDS_METRIC).counter().count()).isEqualTo(1);
  }

  private static OutboxRecordMetadata metadata() {
    return new OutboxRecordMetadata(EXCHANGE_ID.toString(), "handler", Instant.EPOCH, Map.of(), 0, "record",
      "default");
  }
}
