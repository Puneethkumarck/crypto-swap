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
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

// The one sender of the outbox's records: each goes, as JSON, to the topic EventRouting names for its contract,
// with the record's key. A send that fails or is not acknowledged in time throws, so Namastack retries it; when its
// retries run out the fallback logs and counts the record, and it stays FAILED for an operator.
@Slf4j
@Component
@RequiredArgsConstructor
class ComplianceOutboxHandler {

  static final String FAILED_METRIC = "outbox.records.failed";
  static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);

  private final KafkaTemplate<String, String> kafkaTemplate;
  private final EventRouting routing;
  private final JsonMapper jsonMapper;
  private final MeterRegistry meterRegistry;

  @OutboxHandler
  public void handle(Object payload, OutboxRecordMetadata metadata) {
    var route = routing.outputFor(payload.getClass());
    try {
      kafkaTemplate.send(route.destination(), metadata.getKey(), jsonMapper.writeValueAsString(payload))
        .get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted sending to " + route.destination(), e);
    } catch (ExecutionException | TimeoutException e) {
      throw new IllegalStateException("Send failed to " + route.destination(), e);
    }
  }

  @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
  public void onRetriesExhausted(Object payload, OutboxFailureContext context) {
    log.error("Outbox record failed recordId={} key={} failures={}", context.getRecordId(), context.getRecordKey(),
      context.getFailureCount(), context.getLastFailure());
    meterRegistry.counter(FAILED_METRIC).increment();
  }
}
