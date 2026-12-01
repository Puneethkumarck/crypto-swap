package com.cryptoswap.compliance.infrastructure.stream;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.application.config.EventRouting;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

class ComplianceOutboxHandlerTest {

  private static final String TOPIC = "results";
  private static final DepositScreeningDecision PAYLOAD = new DepositScreeningDecision(SOME_EXCHANGE_ID, "ref",
    Decision.HOLD);
  private static final String JSON = """
    {"exchangeId":"%s","reference":"ref","decision":"HOLD"}""".formatted(SOME_EXCHANGE_ID);

  @SuppressWarnings("unchecked")
  private final KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private final ComplianceOutboxHandler handler = new ComplianceOutboxHandler(kafkaTemplate,
    new EventRouting(3, Map.of(), Map.of(DepositScreeningDecision.class.getSimpleName(),
      new EventRouting.Route(EventRouting.Channel.KAFKA, TOPIC))),
    JsonMapper.builder().build(), meterRegistry);

  @Test
  void shouldSendThePayloadAsJsonUnderTheRecordKey() {
    // given
    given(kafkaTemplate.send(TOPIC, SOME_EXCHANGE_ID.toString(), JSON))
      .willReturn(CompletableFuture.completedFuture(new SendResult<>(null, null)));

    // when
    var thrown = catchThrowable(() -> handler.handle(PAYLOAD, metadata()));

    // then
    assertThat(thrown).isNull();
  }

  @Test
  void shouldThrowWhenTheSendFailsSoTheOutboxRetries() {
    // given
    given(kafkaTemplate.send(TOPIC, SOME_EXCHANGE_ID.toString(), JSON))
      .willReturn(CompletableFuture.failedFuture(new TimeoutException("no broker")));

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
