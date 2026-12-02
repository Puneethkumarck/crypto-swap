package com.cryptoswap.custody.application.job;

import com.cryptoswap.custody.domain.transfer.TransferOverdueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Alerts an operator of each send the custody vendor accepted that has not confirmed on chain within
// application.transfer.confirmation-deadline, on one replica at a time (#85). It holds no logic
// and asks the vendor nothing: the domain finds the transfers, logs each at ERROR once, and counts
// a failed alert against its transfer up to application.schedule.transfer-confirmation-overdue
// .max-attempts. Always on in production; the test profiles and application-local.yml switch it
// off.
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "application.schedule.transfer-confirmation-overdue.enabled", havingValue = "true", matchIfMissing = true)
class TransferConfirmationOverdueJob {

  private final TransferOverdueService transferOverdueService;

  @Scheduled(fixedDelayString = "${application.schedule.transfer-confirmation-overdue.fixed-delay}", initialDelayString = "${application.schedule.transfer-confirmation-overdue.initial-delay}")
  @SchedulerLock(name = "transferConfirmationOverdueTask", lockAtMostFor = "PT10M")
  void alertOverdue() {
    var alerted = transferOverdueService.alertOverdue();
    if (alerted > 0) {
      log.info("Transfers overdue for their confirmation alerted on count={}", alerted);
    }
  }
}
