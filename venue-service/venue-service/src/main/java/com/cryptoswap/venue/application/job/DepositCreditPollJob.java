package com.cryptoswap.venue.application.job;

import com.cryptoswap.venue.domain.depositwatch.DepositCreditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Asks the Venue about every open deposit watch, on one replica at a time. It holds no logic: each
// watch goes to the domain, and one that fails does not stop the others.
@Slf4j
@Component
@RequiredArgsConstructor
class DepositCreditPollJob {

  private final DepositCreditService depositCreditService;

  @Scheduled(fixedDelayString = "${application.schedule.deposit-credit-poll.fixed-delay}", initialDelayString = "${application.schedule.deposit-credit-poll.initial-delay}")
  @SchedulerLock(name = "depositCreditPollTask", lockAtMostFor = "PT10M")
  void poll() {
    for (var watchId : depositCreditService.openWatches()) {
      try {
        depositCreditService.check(watchId);
      } catch (RuntimeException e) {
        log.error("Deposit watch check failed watchId={}", watchId, e);
      }
    }
  }
}
