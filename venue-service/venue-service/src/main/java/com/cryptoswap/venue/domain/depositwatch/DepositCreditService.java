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

@Slf4j
@Service
@RequiredArgsConstructor
public class DepositCreditService {

  public enum CheckOutcome {
    CHECKED, VENUE_DOWN
  }

  private final DepositWatchRepository repository;
  private final VenueDeposits venue;
  private final DepositWatchCommandHandler commandHandler;
  private final DepositWatchLimits limits;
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
