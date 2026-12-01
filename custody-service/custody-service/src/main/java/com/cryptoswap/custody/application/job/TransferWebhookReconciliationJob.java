package com.cryptoswap.custody.application.job;

import com.cryptoswap.custody.domain.exceptions.TransferWebhookReconciliationException;
import com.cryptoswap.custody.domain.webhook.TransferWebhookService;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Makes sure the custody vendor holds each wallet's transfer webhooks, soon after start-up and then
// periodically, on one replica at a time. It holds no logic: the domain reconciles every wallet.
// Off the start-up path, so a vendor that is down never stops the service from starting. The
// FAILED gauge reads 1 from a run that fails until one succeeds; an alert fires on it. Always on in
// production; the test profiles and application-local.yml switch it off.
@Slf4j
@Component
@ConditionalOnProperty(name = "application.schedule.transfer-webhook-reconciliation.enabled", havingValue = "true", matchIfMissing = true)
class TransferWebhookReconciliationJob {

  static final String FAILED = "transfer.webhooks.reconciliation.failed";

  private final TransferWebhookService transferWebhookService;
  private final AtomicInteger failed = new AtomicInteger();

  TransferWebhookReconciliationJob(TransferWebhookService transferWebhookService, MeterRegistry meterRegistry) {
    this.transferWebhookService = transferWebhookService;
    Gauge.builder(FAILED, failed, AtomicInteger::get)
      .description("1 when the last run failed to reconcile the custody vendor's transfer webhooks")
      .register(meterRegistry);
  }

  @Scheduled(fixedDelayString = "${application.schedule.transfer-webhook-reconciliation.fixed-delay}", initialDelayString = "${application.schedule.transfer-webhook-reconciliation.initial-delay}")
  @SchedulerLock(name = "transferWebhookReconciliationTask", lockAtMostFor = "PT10M")
  void reconcile() {
    try {
      transferWebhookService.reconcile();
    } catch (TransferWebhookReconciliationException | IllegalStateException e) {
      // IllegalStateException: an Asset with no vendor wallet configured.
      failed.set(1);
      log.error("Reconciling the transfer webhooks failed; deposits may go unreported until a run succeeds", e);
      return;
    }
    failed.set(0);
    log.info("Transfer webhooks are reconciled");
  }
}
