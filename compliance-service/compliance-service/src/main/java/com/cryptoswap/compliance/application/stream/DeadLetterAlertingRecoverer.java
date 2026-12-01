package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.application.config.EventRouting;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.util.Collection;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;

// Sends a record that failed for good to its topic's dead-letter topic, and raises the alert: an ERROR log and the
// messaging.dlq.messages counter, tagged with the dead-letter topic, on which the alert rule fires (ADR-0014). The
// counter of every dead-letter topic exists from start-up at zero, so the first record after a restart is an
// increase the rule can see.
@Slf4j
public class DeadLetterAlertingRecoverer implements ConsumerRecordRecoverer {

  public static final String METRIC = "messaging.dlq.messages";
  static final String TAG = "queue";

  private final DeadLetterPublishingRecoverer deadLetterPublisher;
  private final MeterRegistry meterRegistry;

  public DeadLetterAlertingRecoverer(DeadLetterPublishingRecoverer deadLetterPublisher, MeterRegistry meterRegistry,
    Collection<String> consumedTopics) {
    this.deadLetterPublisher = deadLetterPublisher;
    this.meterRegistry = meterRegistry;
    consumedTopics.forEach(topic -> meterRegistry.counter(METRIC, TAG, topic + EventRouting.DEAD_LETTER_SUFFIX));
  }

  @Override
  public void accept(ConsumerRecord<?, ?> record, Exception exception) {
    var deadLetterTopic = record.topic() + EventRouting.DEAD_LETTER_SUFFIX;
    log.error("Sending record {}-{}@{} with key {} to {}", record.topic(), record.partition(), record.offset(),
      record.key(), deadLetterTopic, exception);
    deadLetterPublisher.accept(record, exception);
    meterRegistry.counter(METRIC, TAG, deadLetterTopic).increment();
  }
}
