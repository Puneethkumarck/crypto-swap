package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.transfer.model.core.ConfirmationDeadline;
import com.cryptoswap.custody.domain.transfer.model.core.OverdueAlertAttempts;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Service;

// Alerts an operator, once each, of every send the custody vendor accepted longer ago than the
// confirmation deadline that has not confirmed on chain (#85). It asks the vendor nothing and
// changes no status: the transfer stays in flight, and a later webhook still settles it. Each
// transfer is alerted on in its own transaction, and a failure is counted on it and the run goes
// on; at max-attempts the job gives that alert up (the scheduled-job rule). Each page starts after
// the last transfer of the one before, so a run tries each transfer once and none holds the head.
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferOverdueService {

  static final int PAGE_SIZE = 100;

  private final TransferRepository transfers;
  private final TransferCommandHandler commandHandler;
  private final ConfirmationDeadline deadline;
  private final OverdueAlertAttempts attempts;
  private final Clock clock;

  // The number of transfers alerted on.
  public int alertOverdue() {
    var acceptedBefore = clock.instant().minus(deadline.duration());
    var alerted = 0;
    var page = transfers.findOverdue(acceptedBefore, attempts.max(), null, PAGE_SIZE);
    while (!page.isEmpty()) {
      for (var overdue : page) {
        if (alert(overdue)) {
          alerted++;
        }
      }
      if (page.size() < PAGE_SIZE) {
        break;
      }
      page = transfers.findOverdue(acceptedBefore, attempts.max(), page.getLast(), PAGE_SIZE);
    }
    return alerted;
  }

  // Any failure is caught, so one transfer never stops the run for the others.
  private boolean alert(Transfer overdue) {
    var publicId = overdue.publicId();
    try {
      return commandHandler.alertOverdue(publicId);
    } catch (RuntimeException e) {
      log.warn("Transfer overdue alert failed; counted, and tried again at the next run transferId={}", publicId, e);
    }
    try {
      commandHandler.countFailedOverdueAlert(publicId, attempts.max());
    } catch (RuntimeException e) {
      log.error("Transfer overdue alert failure could not be counted transferId={}", publicId, e);
    }
    return false;
  }
}
