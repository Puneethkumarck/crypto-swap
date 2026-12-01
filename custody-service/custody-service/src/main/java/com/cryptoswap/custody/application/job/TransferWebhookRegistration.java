package com.cryptoswap.custody.application.job;

import com.cryptoswap.custody.application.config.TransferWebhookRegistrationProperties;
import com.cryptoswap.custody.domain.webhook.TransferWebhookService;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

// Registers the custody vendor's transfer webhooks once the service has started, on a thread of
// its own, so a vendor that is down never stops the service from starting. A failed attempt is
// tried again after a growing backoff; each attempt lists the webhooks again before adding, so an
// add that timed out is not repeated blindly. When every attempt has failed, the FAILED gauge
// reads 1 until the next start, and an alert fires on it.
@Slf4j
@Component
public class TransferWebhookRegistration implements DisposableBean {

  static final String FAILED = "transfer.webhooks.reconciliation.failed";

  private final TransferWebhookService service;
  private final TransferWebhookRegistrationProperties properties;
  private final Clock clock;
  private final TaskScheduler scheduler;
  private final @Nullable ThreadPoolTaskScheduler ownScheduler;
  private final AtomicInteger failed = new AtomicInteger();

  @Autowired
  public TransferWebhookRegistration(TransferWebhookService service, TransferWebhookRegistrationProperties properties,
    Clock clock, MeterRegistry meterRegistry) {
    this(service, properties, clock, meterRegistry, newScheduler(), true);
  }

  TransferWebhookRegistration(TransferWebhookService service, TransferWebhookRegistrationProperties properties,
    Clock clock, MeterRegistry meterRegistry, TaskScheduler scheduler) {
    this(service, properties, clock, meterRegistry, scheduler, false);
  }

  private TransferWebhookRegistration(TransferWebhookService service,
    TransferWebhookRegistrationProperties properties, Clock clock, MeterRegistry meterRegistry,
    TaskScheduler scheduler, boolean owned) {
    this.service = service;
    this.properties = properties;
    this.clock = clock;
    this.scheduler = scheduler;
    this.ownScheduler = owned ? (ThreadPoolTaskScheduler) scheduler : null;
    Gauge.builder(FAILED, failed, AtomicInteger::get)
      .description("1 when custody-service gave up registering the custody vendor's transfer webhooks")
      .register(meterRegistry);
  }

  @EventListener(ApplicationReadyEvent.class)
  public void start() {
    if (!properties.enabled()) {
      log.info("Transfer webhook registration is switched off");
      return;
    }
    var _ = scheduler.schedule(() -> attempt(1, properties.initialBackoff()), clock.instant());
  }

  void attempt(int attempt, Duration backoff) {
    try {
      service.reconcile();
    } catch (RuntimeException e) {
      if (attempt >= properties.maxAttempts()) {
        failed.set(1);
        log.error("Gave up registering the transfer webhooks; deposits may go unreported attempts={}", attempt, e);
        return;
      }
      log.error("Registering the transfer webhooks failed; trying again attempt={} retryIn={}", attempt, backoff, e);
      var next = grow(backoff);
      var _ = scheduler.schedule(() -> attempt(attempt + 1, next), clock.instant().plus(backoff));
      return;
    }
    failed.set(0);
    log.info("Transfer webhooks are registered attempt={}", attempt);
  }

  private Duration grow(Duration backoff) {
    var grown = Duration.ofMillis(Math.round(backoff.toMillis() * properties.multiplier()));
    return grown.compareTo(properties.maxBackoff()) > 0 ? properties.maxBackoff() : grown;
  }

  @Override
  public void destroy() {
    if (ownScheduler != null) {
      ownScheduler.shutdown();
    }
  }

  private static ThreadPoolTaskScheduler newScheduler() {
    var scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(1);
    scheduler.setThreadNamePrefix("transfer-webhooks-");
    scheduler.setDaemon(true);
    scheduler.initialize();
    return scheduler;
  }
}
