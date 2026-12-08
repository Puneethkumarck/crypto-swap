package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.application.config.EventRouting;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.stereotype.Component;

@Slf4j
@Component(DeadLetterConsumer.BINDING)
public class DeadLetterConsumer implements Consumer<Message<byte[]>> {

  public static final String METRIC = "messaging.dlq.messages";
  static final String BINDING = "depositScreeningRequestDeadLetters";
  static final String TAG = "queue";
  static final String ORIGINAL_TOPIC = "x-original-topic";
  static final String EXCEPTION_CLASS = "x-exception-fqcn";
  static final String EXCEPTION_MESSAGE = "x-exception-message";

  private final MeterRegistry meterRegistry;

  public DeadLetterConsumer(MeterRegistry meterRegistry, EventRouting routing) {
    this.meterRegistry = meterRegistry;
    routing.inbound().values()
      .forEach(topic -> meterRegistry.counter(METRIC, TAG, topic + EventRouting.DEAD_LETTER_SUFFIX));
  }

  @Override
  public void accept(Message<byte[]> message) {
    var headers = message.getHeaders();
    var deadLetterTopic = text(headers, KafkaHeaders.RECEIVED_TOPIC);
    log.error("Dead letter topic={} originalTopic={} key={} exception={} message={}", deadLetterTopic,
      text(headers, ORIGINAL_TOPIC), text(headers, KafkaHeaders.RECEIVED_KEY), text(headers, EXCEPTION_CLASS),
      text(headers, EXCEPTION_MESSAGE));
    meterRegistry.counter(METRIC, TAG, deadLetterTopic == null ? "unknown" : deadLetterTopic).increment();
  }

  private static @Nullable String text(MessageHeaders headers, String name) {
    var value = headers.get(name);
    if (value == null) {
      return null;
    }
    return value instanceof byte[] bytes ? new String(bytes, StandardCharsets.UTF_8) : value.toString();
  }
}
