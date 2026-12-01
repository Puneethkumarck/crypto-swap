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
  // The last watch the Venue answered about. Each poll goes on after it and starts again from the
  // oldest watch once none is left, so every open watch is asked about in turn, however many never
  // credit, and a poll the Venue stops goes on from the watch it could not ask about. The poll runs
  // on one replica at a time; another replica starts from the oldest watch.
  private final AtomicReference<@Nullable UUID> cursor = new AtomicReference<>();

  public List<UUID> openWatches() {
    var after = cursor.get();
    var page = repository.findWatchingAfter(after, limits.watchesPerPoll());
    if (page.isEmpty() && after != null) {
      cursor.set(null);
      return repository.findWatchingAfter(null, limits.watchesPerPoll());
    }
    return page;
  }

  public CheckOutcome check(UUID watchId) {
    var found = repository.findById(watchId).filter(DepositWatch::isWatching);
    if (found.isEmpty()) {
      cursor.set(watchId);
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
    // The Venue answered about this watch: the next poll goes on after it, even if handling the
    // answer fails, so a watch whose handling keeps failing cannot hold the head of the queue.
    cursor.set(watchId);
    switch (deposit) {
      case VenueDeposit.Pending() -> log.debug("Deposit not yet credited watchId={} exchangeId={}", watch.publicId(),
        watch.exchangeId());
      case VenueDeposit.Credited(var amount) -> commandHandler.credit(watch.id(), amount);
      case VenueDeposit.Unusable(var reason) -> commandHandler.recordFailedCheck(watch.id(), reason);
    }
    return CheckOutcome.CHECKED;
  }
}
