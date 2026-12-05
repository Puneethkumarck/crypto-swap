package com.cryptoswap.exchange.application.stream;

import com.cryptoswap.exchange.application.config.EventRouting;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.stereotype.Component;

// The depositNotificationDeadLetters binding: reads every consumed topic's dead-letter topic (the deposit
// notifications', the deposit drops', the Posting results', the screening decisions', the transfer results', the Venue
// credits', the Venue Order results', the withdrawal results' and the Notifier's Status changes'; the name is kept so
// the group's offsets are) on a consumer group of its own, so each record the binder sends there is logged at ERROR and
// counted on messaging.dlq.messages, tagged with the dead-letter topic, on which the alert rule fires (ADR-0014). The
// counter of every dead-letter topic exists from start-up at zero, so the first record after a restart is an increase
// the rule can see. The record stays on the topic for an operator.
@Slf4j
@Component(DeadLetterConsumer.BINDING)
public class DeadLetterConsumer implements Consumer<Message<byte[]>> {

  public static final String METRIC = "messaging.dlq.messages";
  static final String BINDING = "depositNotificationDeadLetters";
  static final String TAG = "queue";
  // Headers the Kafka binder adds to a dead-lettered record.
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
