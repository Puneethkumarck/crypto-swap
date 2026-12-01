package com.cryptoswap.venue.infrastructure.stream;

import com.cryptoswap.venue.application.config.EventRouting;
import io.micrometer.core.instrument.MeterRegistry;
import io.namastack.outbox.annotation.OutboxFallbackHandler;
import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxFallbackDisposition;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.nio.charset.StandardCharsets;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

// The one sender of venue-service's outbound messages. Namastack calls it after the outbox record's
// transaction commits; a failed send throws, so the record is retried with backoff and, when the
// retries are spent, counted and logged by the fallback.
@Slf4j
@Component
@RequiredArgsConstructor
class VenueOutboxHandler {

  static final String FAILED_RECORDS = "outbox.records.failed";

  private final StreamBridge streamBridge;
  private final EventRouting routing;
  private final MeterRegistry meterRegistry;

  @OutboxHandler
  public void handle(Object payload, OutboxRecordMetadata metadata) {
    var route = routing.outputFor(payload.getClass());
    switch (route.channel()) {
      case KAFKA -> {
        var message = MessageBuilder.withPayload(payload)
          // The binder writes keys as bytes, as it does when it dead-letters a record; the key is
          // the Exchange ID's text in UTF-8.
          .setHeader(KafkaHeaders.KEY, metadata.getKey().getBytes(StandardCharsets.UTF_8))
          .build();
        if (!streamBridge.send(route.destination(), message)) {
          throw new IllegalStateException("Send failed for destination " + route.destination());
        }
      }
    }
  }

  @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
  public void onRetriesExhausted(Object payload, OutboxFailureContext context) {
    log.error("Outbox record failed recordId={} key={} type={} failures={}", context.getRecordId(),
      context.getRecordKey(), payload.getClass().getSimpleName(), context.getFailureCount(), context.getLastFailure());
    meterRegistry.counter(FAILED_RECORDS).increment();
  }
}
