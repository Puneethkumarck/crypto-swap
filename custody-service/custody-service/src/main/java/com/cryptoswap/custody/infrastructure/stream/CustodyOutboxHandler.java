package com.cryptoswap.custody.infrastructure.stream;

import com.cryptoswap.custody.application.config.EventRouting;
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

@Slf4j
@Component
@RequiredArgsConstructor
class CustodyOutboxHandler {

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
          .setHeader(KafkaHeaders.KEY, metadata.getKey().getBytes(StandardCharsets.UTF_8))
          .build();
        if (!streamBridge.send(route.destination(), message)) {
          throw new IllegalStateException("Send failed for binding " + route.destination());
        }
      }
    }
  }

  @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
  public void onRetriesExhausted(Object payload, OutboxFailureContext context) {
    log.error("Outbox record failed recordId={} key={} type={} failures={}", context.getRecordId(),
      context.getRecordKey(), payload.getClass().getSimpleName(), context.getFailureCount(),
      context.getLastFailure());
    meterRegistry.counter(FAILED_RECORDS).increment();
  }
}
