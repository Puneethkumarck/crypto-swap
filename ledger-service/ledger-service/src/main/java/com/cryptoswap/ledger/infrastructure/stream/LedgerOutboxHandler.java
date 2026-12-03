package com.cryptoswap.ledger.infrastructure.stream;

import com.cryptoswap.ledger.application.config.EventRouting;
import io.micrometer.core.instrument.MeterRegistry;
import io.namastack.outbox.annotation.OutboxFallbackHandler;
import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxFallbackDisposition;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

// The only class that sends to Kafka. Namastack calls it after the outbox record's transaction has committed and
// retries it with backoff when the send fails.
@Slf4j
@Component
@RequiredArgsConstructor
class LedgerOutboxHandler {

  static final String FAILED_RECORDS_METRIC = "outbox.records.failed";

  private final StreamBridge streamBridge;
  private final EventRouting routing;
  private final MeterRegistry meterRegistry;

  @OutboxHandler
  public void handle(Object payload, OutboxRecordMetadata metadata) {
    var route = routing.outputFor(payload.getClass());
    var message = MessageBuilder.withPayload(payload)
      // The Kafka key is the Exchange ID, or the Deposit Address of a Posting with no Exchange (ADR-0014).
      .setHeader(KafkaHeaders.KEY, metadata.getKey())
      .build();
    if (!streamBridge.send(route.destination(), message)) {
      throw new IllegalStateException("Send failed for " + route.destination());
    }
  }

  @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
  public void onRetriesExhausted(Object payload, OutboxFailureContext context) {
    log.error("Outbox record failed recordId={} key={} failures={}", context.getRecordId(), context.getRecordKey(),
      context.getFailureCount(), context.getLastFailure());
    meterRegistry.counter(FAILED_RECORDS_METRIC).increment();
  }
}
