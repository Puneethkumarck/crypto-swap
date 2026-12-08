package com.cryptoswap.venue.application.job;

import com.cryptoswap.venue.domain.depositwatch.DepositCreditService;
import com.cryptoswap.venue.domain.depositwatch.DepositCreditService.CheckOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
class DepositCreditPollJob {

  private final DepositCreditService depositCreditService;

  @Scheduled(fixedDelayString = "${application.schedule.deposit-credit-poll.fixed-delay}", initialDelayString = "${application.schedule.deposit-credit-poll.initial-delay}")
  @SchedulerLock(name = "depositCreditPollTask", lockAtMostFor = "PT10M")
  void poll() {
    for (var watchId : depositCreditService.openWatches()) {
      CheckOutcome outcome;
      try {
        outcome = depositCreditService.check(watchId);
      } catch (RuntimeException e) {
        log.error("Deposit watch check failed internalId={}", watchId, e);
        continue;
      }
      if (outcome == CheckOutcome.VENUE_DOWN) {
        return;
      }
    }
  }
}
