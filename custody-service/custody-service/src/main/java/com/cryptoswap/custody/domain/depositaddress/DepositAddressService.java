package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolLowLevels;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Assigned;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Claimed;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.InProgress;
import com.cryptoswap.custody.domain.depositaddress.model.core.ReservationTimings;
import com.cryptoswap.custody.domain.depositaddress.model.events.AssignDepositAddressCommand;
import com.cryptoswap.custody.domain.exceptions.DepositAddressWaitException;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Assigns a Deposit Address to an Exchange, the one synchronous state change between services
// (ADR-0010). Not transactional: the custody vendor is called with no transaction open and no
// lock held, only for a slot the handler has reserved and committed (ADR-0004). A failed vendor
// call or fill releases its slot; a request for an Exchange whose reservation another request
// holds waits for that request rather than asking the vendor itself. An assignment that leaves the pool
// below its low level is logged at ERROR, which alerts (#46); reading the pool for that never fails it.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositAddressService {

  private final DepositAddressCommandHandler handler;
  private final Wallet wallet;
  private final Pause pause;
  private final ReservationTimings timings;
  private final Clock clock;
  private final DepositAddressPoolQueryHandler pools;
  private final PoolLowLevels lowLevels;

  public DepositAddress assign(UUID exchangeId, Asset asset) {
    var depositAddress = assignOrWait(exchangeId, asset);
    alertIfLow(exchangeId, asset);
    return depositAddress;
  }

  private void alertIfLow(UUID exchangeId, Asset asset) {
    try {
      var pool = pools.poolOf(asset);
      if (lowLevels.isLow(pool)) {
        log.error("Deposit Address pool low exchangeId={} asset={} remaining={} lowLevel={}", exchangeId, asset,
          pool.remaining(), lowLevels.levelOf(asset));
      }
    } catch (RuntimeException e) {
      log.warn("Could not read the Deposit Address pool after an assignment exchangeId={} asset={}", exchangeId,
        asset, e);
    }
  }

  private DepositAddress assignOrWait(UUID exchangeId, Asset asset) {
    var command = new AssignDepositAddressCommand(exchangeId, asset);
    var giveUpAt = clock.instant().plus(timings.longestWait());
    while (true) {
      try {
        switch (handler.reserve(command)) {
          case Assigned(var depositAddress) -> {
            return depositAddress;
          }
          case Claimed(var slot) -> {
            var filled = issueInto(slot);
            if (filled.isPresent()) {
              return filled.get();
            }
          }
          case InProgress(var claimedUntil) -> {
            if (clock.instant().isAfter(giveUpAt)) {
              throw DepositAddressWaitException.gaveUp(exchangeId, asset, timings.longestWait());
            }
            log.debug("Waiting for a concurrent assignment exchangeId={} asset={} claimedUntil={}", exchangeId, asset,
              claimedUntil);
            pause.pause(timings.pollInterval());
          }
        }
      } catch (ExchangeHoldsDepositAddressException e) {
        log.info("Deposit Address reserved by a concurrent request exchangeId={} asset={}", exchangeId, asset);
      }
    }
  }

  // Asks the vendor for an address and fills it into the slot. If either step fails, closing the
  // reservation releases the slot; a release that fails too is kept as a suppressed exception of
  // the first failure, and the slot's claim ends instead.
  private Optional<DepositAddress> issueInto(DepositAddress slot) {
    try (var reservation = new HeldReservation(slot)) {
      var issuedAddress = wallet.issueDepositAddress(slot.asset());
      var filled = handler.fillIn(slot, issuedAddress);
      reservation.keep();
      return filled;
    }
  }

  // Releases the slot on close unless the assignment kept it.
  private final class HeldReservation implements AutoCloseable {

    private final DepositAddress slot;
    private boolean kept;

    private HeldReservation(DepositAddress slot) {
      this.slot = slot;
    }

    private void keep() {
      kept = true;
    }

    @Override
    public void close() {
      if (!kept) {
        log.warn("Releasing the Deposit Address reservation after a failed vendor call or fill "
          + "depositAddressId={} exchangeId={}", slot.id(), slot.exchangeId());
        handler.release(slot);
      }
    }
  }
}
