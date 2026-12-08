package com.cryptoswap.exchange.application.job;

import com.cryptoswap.exchange.domain.creationlimit.CreationLimiter;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "application.schedule.creation-attempt-cleanup.enabled", havingValue = "true", matchIfMissing = true)
class CreationAttemptCleanupJob {

  private final CreationLimiter creationLimiter;

  @Scheduled(fixedDelayString = "${application.schedule.creation-attempt-cleanup.fixed-delay}", initialDelayString = "${application.schedule.creation-attempt-cleanup.initial-delay}")
  @SchedulerLock(name = "creationAttemptCleanupTask", lockAtMostFor = "PT10M")
  void deleteAttemptsPastTheWindow() {
    creationLimiter.deleteAttemptsPastTheWindow();
  }
}
