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
import org.springframework.stereotype.Service;

// Asks the Venue about open watches, with no transaction open, and hands a credit to the command
// handler. A Venue that cannot answer, limits us or refuses our configuration fails every watch
// alike, so it counts against none: the watch is asked about again on the next poll.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositCreditService {

  private final DepositWatchRepository repository;
  private final VenueDeposits venue;
  private final DepositWatchCommandHandler commandHandler;
  private final DepositWatchLimits limits;

  public List<UUID> openWatches() {
    return repository.findWatching(limits.watchesPerPoll());
  }

  public void check(UUID watchId) {
    var found = repository.findById(watchId).filter(DepositWatch::isWatching);
    if (found.isEmpty()) {
      return;
    }
    var watch = found.get();
    VenueDeposit deposit;
    try {
      deposit = venue.deposit(watch.asset(), watch.transactionHash(), watch.requestedAt());
    } catch (VenueUnavailableException | VenueRefusedException e) {
      log.warn("Deposit watch not checked, no answer from the Venue watchId={} exchangeId={} reason={}", watch.id(),
        watch.exchangeId(), e.getMessage());
      return;
    }
    switch (deposit) {
      case VenueDeposit.Pending() -> log.debug("Deposit not yet credited watchId={} exchangeId={}", watch.id(),
        watch.exchangeId());
      case VenueDeposit.Credited(var amount) -> commandHandler.credit(watch.id(), amount);
    }
  }
}
