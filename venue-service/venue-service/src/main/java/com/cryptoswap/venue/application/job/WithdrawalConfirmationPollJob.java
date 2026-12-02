package com.cryptoswap.venue.application.job;

import com.cryptoswap.venue.domain.withdrawal.WithdrawalConfirmationService;
import com.cryptoswap.venue.domain.withdrawal.WithdrawalConfirmationService.CheckOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Asks the Venue about the next page of withdrawals awaiting confirmation, on one replica at a time.
// It holds no logic: each withdrawal goes to the domain. A withdrawal whose check fails does not stop
// the others; a Venue that answers nobody ends the run, so an outage or a rate limit costs one call
// per poll (ADR-0021).
@Slf4j
@Component
@RequiredArgsConstructor
class WithdrawalConfirmationPollJob {

  private final WithdrawalConfirmationService confirmationService;

  @Scheduled(fixedDelayString = "${application.schedule.withdrawal-confirmation-poll.fixed-delay}", initialDelayString = "${application.schedule.withdrawal-confirmation-poll.initial-delay}")
  @SchedulerLock(name = "withdrawalConfirmationPollTask", lockAtMostFor = "PT10M")
  void poll() {
    for (var withdrawalId : confirmationService.openWithdrawals()) {
      CheckOutcome outcome;
      try {
        outcome = confirmationService.check(withdrawalId);
      } catch (RuntimeException e) {
        // Any failure of one withdrawal, expected or not, must not hold the head of the queue.
        log.error("Withdrawal confirmation check failed internalId={}", withdrawalId, e);
        continue;
      }
      if (outcome == CheckOutcome.VENUE_DOWN) {
        return;
      }
    }
  }
}
