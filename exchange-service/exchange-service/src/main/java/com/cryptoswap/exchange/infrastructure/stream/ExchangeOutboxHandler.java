package com.cryptoswap.exchange.infrastructure.stream;

import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.TemporalWorkflowStarter;
import io.micrometer.core.instrument.MeterRegistry;
import io.namastack.outbox.annotation.OutboxFallbackHandler;
import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxFallbackDisposition;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// The one relay of exchange-service's outbox. Namastack calls it after the entry's transaction commits,
// and a failure throws, so the entry is tried again with backoff (ADR-0024: the relay retries a Workflow
// start until it succeeds). max-retries is Integer.MAX_VALUE, so the fallback, which counts and logs an
// entry whose retries are spent, is only a guard against a configuration that lowers it.
@Slf4j
@Component
@RequiredArgsConstructor
class ExchangeOutboxHandler {

  static final String FAILED_RECORDS = "outbox.records.failed";

  private final TemporalWorkflowStarter workflowStarter;
  private final MeterRegistry meterRegistry;

  @OutboxHandler
  public void handle(Object payload, OutboxRecordMetadata metadata) {
    switch (payload) {
      case ExchangeWorkflowStart start -> workflowStarter.start(start);
      default -> throw new IllegalArgumentException("No relay for " + payload.getClass().getSimpleName());
    }
  }

  @OutboxFallbackHandler(disposition = OutboxFallbackDisposition.FAIL)
  public void onRetriesExhausted(Object payload, OutboxFailureContext context) {
    log.error("Outbox record failed recordId={} key={} type={} failures={}", context.getRecordId(),
      context.getRecordKey(), payload.getClass().getSimpleName(), context.getFailureCount(), context.getLastFailure());
    meterRegistry.counter(FAILED_RECORDS).increment();
  }
}
