package com.cryptoswap.venue.application.job;

import com.cryptoswap.venue.domain.withdrawal.WithdrawalConfirmationService;
import com.cryptoswap.venue.domain.withdrawal.WithdrawalConfirmationService.CheckOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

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
        log.error("Withdrawal confirmation check failed internalId={}", withdrawalId, e);
        continue;
      }
      if (outcome == CheckOutcome.VENUE_DOWN) {
        return;
      }
    }
  }
}
