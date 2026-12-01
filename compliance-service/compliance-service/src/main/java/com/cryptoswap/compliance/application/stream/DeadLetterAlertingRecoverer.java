package com.cryptoswap.compliance.application.stream;

import com.cryptoswap.compliance.application.config.EventRouting;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;

// Sends a record that failed for good to its topic's dead-letter topic, and raises the alert: an ERROR log and the
// messaging.dlq.messages counter, tagged with the dead-letter topic, on which the alert rule fires (ADR-0014).
@Slf4j
@RequiredArgsConstructor
public class DeadLetterAlertingRecoverer implements ConsumerRecordRecoverer {

  public static final String METRIC = "messaging.dlq.messages";

  private final DeadLetterPublishingRecoverer deadLetterPublisher;
  private final MeterRegistry meterRegistry;

  @Override
  public void accept(ConsumerRecord<?, ?> record, Exception exception) {
    var deadLetterTopic = record.topic() + EventRouting.DEAD_LETTER_SUFFIX;
    log.error("Sending record {}-{}@{} with key {} to {}", record.topic(), record.partition(), record.offset(),
      record.key(), deadLetterTopic, exception);
    deadLetterPublisher.accept(record, exception);
    meterRegistry.counter(METRIC, "queue", deadLetterTopic).increment();
  }
}
