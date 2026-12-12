package com.cryptoswap.compliance.infrastructure.stream;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.application.config.EventRouting;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.MessageHeaders;

class ComplianceOutboxHandlerTest {

  private static final String TOPIC = "results";
  private static final String ADDRESS_TOPIC = "address-results";
  private static final DepositScreeningDecision PAYLOAD = new DepositScreeningDecision(SOME_EXCHANGE_ID, "ref",
    Decision.HOLD);
  private static final String JSON = """
    {"exchangeId":"%s","reference":"ref","decision":"HOLD"}""".formatted(SOME_EXCHANGE_ID);

  private final StreamBridge streamBridge = mock(StreamBridge.class);
  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private final ComplianceOutboxHandler handler = new ComplianceOutboxHandler(streamBridge,
    new EventRouting(Map.of(), Map.of(DepositScreeningDecision.class.getSimpleName(),
      new EventRouting.Route(EventRouting.Channel.KAFKA, TOPIC), AddressScreeningDecision.class.getSimpleName(),
      new EventRouting.Route(EventRouting.Channel.KAFKA, ADDRESS_TOPIC))),
    JsonMapper.builder().build(), meterRegistry);

  private record Sent(String json, String key, Object contentType) {

    static Sent of(Message<?> message) {
      return new Sent(new String((byte[]) message.getPayload(), StandardCharsets.UTF_8),
        new String((byte[]) message.getHeaders().get(KafkaHeaders.KEY), StandardCharsets.UTF_8),
        message.getHeaders().get(MessageHeaders.CONTENT_TYPE));
    }
  }

  @Test
  void shouldSendThePayloadAsJsonUnderTheRecordKey() {
    // given
    var sent = ArgumentCaptor.<Message<?>>captor();
    given(streamBridge.send(eq(TOPIC), sent.capture())).willReturn(true);

    // when
    handler.handle(PAYLOAD, metadata());

    // then
    assertThat(Sent.of(sent.getValue())).isEqualTo(new Sent(JSON, SOME_EXCHANGE_ID.toString(), "application/json"));
  }

  @Test
  void shouldSendAnAddressScreeningDecisionToItsOwnTopic() {
    // given
    var sent = ArgumentCaptor.<Message<?>>captor();
    given(streamBridge.send(eq(ADDRESS_TOPIC), sent.capture())).willReturn(true);
    var decision = new AddressScreeningDecision(SOME_EXCHANGE_ID, "ref", Decision.REFUSE);

    // when
    handler.handle(decision, metadata());

    // then
    assertThat(Sent.of(sent.getValue())).isEqualTo(new Sent("""
      {"exchangeId":"%s","reference":"ref","decision":"REFUSE"}""".formatted(SOME_EXCHANGE_ID),
      SOME_EXCHANGE_ID.toString(), "application/json"));
  }

  @Test
  void shouldThrowWhenTheSendFailsSoTheOutboxRetries() {
    // given
    given(streamBridge.send(eq(TOPIC), any(Message.class)))
      .willThrow(new MessageDeliveryException("no broker"));

    // when
    var thrown = catchThrowable(() -> handler.handle(PAYLOAD, metadata()));

    // then
    assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("Send failed to " + TOPIC)
      .hasCauseInstanceOf(MessageDeliveryException.class);
  }

  @Test
  void shouldThrowWhenTheBinderRefusesTheSendSoTheOutboxRetries() {
    // given
    given(streamBridge.send(eq(TOPIC), any(Message.class))).willReturn(false);

    // when
    var thrown = catchThrowable(() -> handler.handle(PAYLOAD, metadata()));

    // then
    assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("Send failed to " + TOPIC);
  }

  @Test
  void shouldCountARecordWhoseRetriesRanOut() {
    // given
    var context = new OutboxFailureContext("record-1", SOME_EXCHANGE_ID.toString(), Instant.EPOCH, 6,
      new IllegalStateException("Send failed"), "handler", true, false, Map.of(), "default");

    // when
    handler.onRetriesExhausted(PAYLOAD, context);

    // then
    assertThat(meterRegistry.counter(ComplianceOutboxHandler.FAILED_METRIC).count()).isEqualTo(1.0);
  }

  private static OutboxRecordMetadata metadata() {
    return new OutboxRecordMetadata(SOME_EXCHANGE_ID.toString(), "handler", Instant.EPOCH, Map.of(), 0, "record-1",
      "default");
  }
}
