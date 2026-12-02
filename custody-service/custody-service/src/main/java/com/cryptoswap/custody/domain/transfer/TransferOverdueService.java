package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.transfer.model.core.ConfirmationDeadline;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;

// Alerts an operator, once each, of every send the custody vendor accepted longer ago than the
// confirmation deadline that has not confirmed on chain (#85). It asks the vendor nothing and
// changes no status: the transfer stays in flight, and a later webhook still settles it. Each
// alerted transfer is recorded as such, so the next page is the next transfers.
@Service
@RequiredArgsConstructor
public class TransferOverdueService {

  static final int PAGE_SIZE = 100;

  private final TransferRepository transfers;
  private final TransferCommandHandler commandHandler;
  private final ConfirmationDeadline deadline;
  private final Clock clock;

  // The number of transfers alerted on.
  public int alertOverdue() {
    var acceptedBefore = clock.instant().minus(deadline.duration());
    var alerted = 0;
    var page = transfers.findOverdue(acceptedBefore, PAGE_SIZE);
    while (!page.isEmpty()) {
      page.forEach(commandHandler::alertOverdue);
      alerted += page.size();
      page = page.size() < PAGE_SIZE ? List.of() : transfers.findOverdue(acceptedBefore, PAGE_SIZE);
    }
    return alerted;
  }
}
