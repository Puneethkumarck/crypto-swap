package com.cryptoswap.exchange.infrastructure.stream;

import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.infrastructure.workflow.ApprovalSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.RefundAddressSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.TemporalWorkflowStarter;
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

// The one relay of exchange-service's outbox. Namastack calls it after the entry's transaction commits, and a
// failure throws, so the entry is tried again with backoff. A Workflow start goes to Temporal (ADR-0024: the relay
// retries it until it succeeds), and so does the signal that a Refund Address was given (#31). Every other entry is a contract that goes through the Kafka binder, as JSON, to
// the topic EventRouting names for it, with the entry's key; producer sends are synchronous, so a send the broker
// does not acknowledge throws. max-retries is Integer.MAX_VALUE, so the fallback, which counts and logs an entry
// whose retries are spent, is only a guard against a configuration that lowers it.
@Slf4j
@Component
@RequiredArgsConstructor
class ExchangeOutboxHandler {

  static final String FAILED_RECORDS = "outbox.records.failed";

  private final TemporalWorkflowStarter workflowStarter;
  private final ExchangeWorkflowSignals workflowSignals;
  private final StreamBridge streamBridge;
  private final EventRouting routing;
  private final JsonMapper jsonMapper;
  private final MeterRegistry meterRegistry;

  @OutboxHandler
  public void handle(Object payload, OutboxRecordMetadata metadata) {
    if (payload instanceof ExchangeWorkflowStart start) {
      workflowStarter.start(start);
      return;
    }
    if (payload instanceof RefundAddressSignalEntry given) {
      workflowSignals.refundAddressGiven(given.exchangeId());
      return;
    }
    if (payload instanceof ApprovalSignalEntry answered) {
      workflowSignals.approvalAnswered(answered.exchangeId());
      return;
    }
    send(payload, metadata.getKey());
  }

  @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
  public void onRetriesExhausted(Object payload, OutboxFailureContext context) {
    log.error("Outbox record failed recordId={} key={} type={} failures={}", context.getRecordId(),
      context.getRecordKey(), payload.getClass().getSimpleName(), context.getFailureCount(), context.getLastFailure());
    meterRegistry.counter(FAILED_RECORDS).increment();
  }

  private void send(Object payload, String key) {
    var route = routing.outputFor(payload.getClass());
    var message = MessageBuilder.withPayload(jsonMapper.writeValueAsBytes(payload))
      // The binder writes keys as bytes, as it does when it dead-letters a record: the key's text in UTF-8.
      .setHeader(KafkaHeaders.KEY, key.getBytes(StandardCharsets.UTF_8))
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
}
