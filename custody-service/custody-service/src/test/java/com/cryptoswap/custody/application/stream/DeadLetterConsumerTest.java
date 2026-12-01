package com.cryptoswap.custody.application.stream;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.support.MessageBuilder;

class DeadLetterConsumerTest {

  @Test
  void shouldCountEachDeadLetterByItsOriginalTopic() {
    // given
    var registry = new SimpleMeterRegistry();
    var consumer = new DeadLetterConsumer(registry);
    var message = MessageBuilder.withPayload("{}".getBytes(StandardCharsets.UTF_8))
      .setHeader(DeadLetterConsumer.ORIGINAL_TOPIC, "requests".getBytes(StandardCharsets.UTF_8))
      .setHeader(DeadLetterConsumer.EXCEPTION_CLASS, "NonRetryableMessageException".getBytes(StandardCharsets.UTF_8))
      .setHeader(DeadLetterConsumer.EXCEPTION_MESSAGE, "Invalid payload".getBytes(StandardCharsets.UTF_8))
      .setHeader(KafkaHeaders.RECEIVED_KEY, "key")
      .build();

    // when
    consumer.accept(message);
    consumer.accept(message);

    // then
    assertThat(registry.get(DeadLetterConsumer.METRIC).tag("queue", "requests").counter().count()).isEqualTo(2);
  }

  @Test
  void shouldCountADeadLetterWithoutItsHeaders() {
    // given
    var registry = new SimpleMeterRegistry();
    var consumer = new DeadLetterConsumer(registry);

    // when
    consumer.accept(MessageBuilder.withPayload(new byte[0]).build());

    // then
    assertThat(registry.get(DeadLetterConsumer.METRIC).tag("queue", "unknown").counter().count()).isEqualTo(1);
  }
}
