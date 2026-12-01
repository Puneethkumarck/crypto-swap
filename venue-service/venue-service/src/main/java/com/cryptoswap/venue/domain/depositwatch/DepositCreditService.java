package com.cryptoswap.venue.domain.depositwatch;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchLimits;
import com.cryptoswap.venue.domain.depositwatch.model.core.VenueDeposit;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Asks the Venue about open watches, with no transaction open, and hands a credit to the command
// handler. A Venue that cannot answer, limits us or refuses our configuration fails every watch
// alike, so it counts against none, and the poll stops until its next run.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositCreditService {

  // What a check found out: the Venue answered about the watch, or the Venue answers nobody now.
  public enum CheckOutcome {
    CHECKED, VENUE_DOWN
  }

  private final DepositWatchRepository repository;
  private final VenueDeposits venue;
  private final DepositWatchCommandHandler commandHandler;
  private final DepositWatchLimits limits;
  // Where the last page of open watches ended. Each poll takes the next page and starts again from
  // the oldest watch after the last one, so every open watch is asked about in turn, however many
  // never credit.
  private final AtomicReference<@Nullable UUID> cursor = new AtomicReference<>();

  public List<UUID> openWatches() {
    var page = repository.findWatchingAfter(cursor.get(), limits.watchesPerPoll());
    cursor.set(page.size() < limits.watchesPerPoll() ? null : page.getLast());
    return page;
  }

  public CheckOutcome check(UUID watchId) {
    var found = repository.findById(watchId).filter(DepositWatch::isWatching);
    if (found.isEmpty()) {
      return CheckOutcome.CHECKED;
    }
    var watch = found.get();
    VenueDeposit deposit;
    try {
      deposit = venue.deposit(watch.asset(), watch.transactionHash(), watch.requestedAt());
    } catch (VenueUnavailableException e) {
      log.warn("Deposit watches not checked, the Venue is unavailable watchId={} reason={}", watch.publicId(),
        e.getMessage());
      return CheckOutcome.VENUE_DOWN;
    } catch (VenueRefusedException e) {
      log.error("Deposit watches not checked, the Venue refused our request watchId={}", watch.publicId(), e);
      return CheckOutcome.VENUE_DOWN;
    }
    switch (deposit) {
      case VenueDeposit.Pending() -> log.debug("Deposit not yet credited watchId={} exchangeId={}", watch.publicId(),
        watch.exchangeId());
      case VenueDeposit.Credited(var amount) -> commandHandler.credit(watch.id(), amount);
    }
    return CheckOutcome.CHECKED;
  }
}
