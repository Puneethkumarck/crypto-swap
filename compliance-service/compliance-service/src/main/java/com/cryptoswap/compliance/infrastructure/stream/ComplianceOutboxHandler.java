package com.cryptoswap.compliance.infrastructure.stream;

import com.cryptoswap.compliance.application.config.EventRouting;
import io.micrometer.core.instrument.MeterRegistry;
import io.namastack.outbox.annotation.OutboxFallbackHandler;
import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxFallbackDisposition;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

// The one sender of the outbox's records: each goes through the Kafka binder, as the service's own JSON, to the
// topic EventRouting names for its contract, with the record's key. Producer sends are synchronous, so a send that
// fails or is not acknowledged throws and Namastack retries it; when its retries run out the fallback logs and
// counts the record, and it stays FAILED for an operator.
@Slf4j
@Component
@RequiredArgsConstructor
class ComplianceOutboxHandler {

  static final String FAILED_METRIC = "outbox.records.failed";

  private final StreamBridge streamBridge;
  private final EventRouting routing;
  private final JsonMapper jsonMapper;
  private final MeterRegistry meterRegistry;

  @OutboxHandler
  public void handle(Object payload, OutboxRecordMetadata metadata) {
    var route = routing.outputFor(payload.getClass());
    var message = MessageBuilder.withPayload(jsonMapper.writeValueAsBytes(payload))
      // The binder writes keys as bytes, as it does when it dead-letters a record: the key's text in UTF-8.
      .setHeader(KafkaHeaders.KEY, metadata.getKey().getBytes(StandardCharsets.UTF_8))
      .setHeader(MessageHeaders.CONTENT_TYPE, MimeTypeUtils.APPLICATION_JSON_VALUE)
      .build();
    boolean sent;
    try {
      sent = streamBridge.send(route.destination(), message);
    } catch (RuntimeException e) {
      throw new IllegalStateException("Send failed to " + route.destination(), e);
    }
    if (!sent) {
      throw new IllegalStateException("Send failed to " + route.destination());
    }
  }

  @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
  public void onRetriesExhausted(Object payload, OutboxFailureContext context) {
    log.error("Outbox record failed recordId={} key={} failures={}", context.getRecordId(), context.getRecordKey(),
      context.getFailureCount(), context.getLastFailure());
    meterRegistry.counter(FAILED_METRIC).increment();
  }
}
