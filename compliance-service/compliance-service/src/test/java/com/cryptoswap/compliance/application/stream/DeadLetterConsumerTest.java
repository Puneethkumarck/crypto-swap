package com.cryptoswap.compliance.application.stream;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.application.config.EventRouting;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.support.MessageBuilder;

class DeadLetterConsumerTest {

  private static final EventRouting ROUTING = new EventRouting(Map.of("deposit-screening-request", "requests"),
    Map.of());

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private final DeadLetterConsumer consumer = new DeadLetterConsumer(meterRegistry, ROUTING);

  @Test
  void shouldCountEveryDeadLetterTopicAtZeroFromStartUp() {
    // when
    var counter = meterRegistry.find(DeadLetterConsumer.METRIC).tag("queue", "requests-dlt").counter();

    // then
    assertThat(counter).extracting(Counter::count).isEqualTo(0.0);
  }

  @Test
  void shouldCountADeadLetterUnderItsDeadLetterTopic() {
    // given
    var message = MessageBuilder.withPayload("not json".getBytes(StandardCharsets.UTF_8))
      .setHeader(KafkaHeaders.RECEIVED_TOPIC, "requests-dlt")
      .setHeader(KafkaHeaders.RECEIVED_KEY, "key".getBytes(StandardCharsets.UTF_8))
      .setHeader(DeadLetterConsumer.ORIGINAL_TOPIC, "requests".getBytes(StandardCharsets.UTF_8))
      .setHeader(DeadLetterConsumer.EXCEPTION_CLASS, "java.lang.IllegalStateException".getBytes(StandardCharsets.UTF_8))
      .build();

    // when
    consumer.accept(message);

    // then
    assertThat(meterRegistry.counter(DeadLetterConsumer.METRIC, "queue", "requests-dlt").count()).isEqualTo(1.0);
  }

  @Test
  void shouldCountADeadLetterWithoutATopicAsUnknown() {
    // given
    var message = MessageBuilder.withPayload(new byte[0]).build();

    // when
    consumer.accept(message);

    // then
    assertThat(meterRegistry.counter(DeadLetterConsumer.METRIC, "queue", "unknown").count()).isEqualTo(1.0);
  }
}
