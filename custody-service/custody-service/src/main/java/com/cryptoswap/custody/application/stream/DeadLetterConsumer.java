package com.cryptoswap.custody.application.stream;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;

// A dead-letter binding: reads one consumed topic's dead-letter topic on its own consumer group, so each record that
// lands there is logged at ERROR and counted on messaging.dlq.messages, the metric the alert watches (ADR-0014). It
// leaves the record on the topic for an operator to inspect or replay. Each consumed topic has its own component
// extending it, named after its dead-letter binding.
@Slf4j
public class DeadLetterConsumer implements Consumer<Message<byte[]>> {

  public static final String METRIC = "messaging.dlq.messages";
  // Headers the Kafka binder adds to a dead-lettered record.
  static final String ORIGINAL_TOPIC = "x-original-topic";
  static final String EXCEPTION_CLASS = "x-exception-fqcn";
  static final String EXCEPTION_MESSAGE = "x-exception-message";

  private final MeterRegistry meterRegistry;

  public DeadLetterConsumer(MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
  }

  @Override
  public void accept(Message<byte[]> message) {
    var headers = message.getHeaders();
    var originalTopic = text(headers, ORIGINAL_TOPIC);
    log.error("Dead letter originalTopic={} key={} exception={} message={}", originalTopic,
      text(headers, KafkaHeaders.RECEIVED_KEY),
      text(headers, EXCEPTION_CLASS), text(headers, EXCEPTION_MESSAGE));
    Counter.builder(METRIC)
      .description("Records that reached a dead-letter topic")
      .tag("queue", originalTopic == null ? "unknown" : originalTopic)
      .register(meterRegistry)
      .increment();
  }

  private static @Nullable String text(MessageHeaders headers, String name) {
    var value = headers.get(name);
    if (value == null) {
      return null;
    }
    return value instanceof byte[] bytes ? new String(bytes, StandardCharsets.UTF_8) : value.toString();
  }
}
