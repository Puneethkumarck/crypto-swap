package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Assigned;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Claimed;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.InProgress;
import com.cryptoswap.custody.domain.depositaddress.model.core.ReservationTimings;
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
// holds waits for that request rather than asking the vendor itself.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositAddressService {

  private final AssignDepositAddressHandler handler;
  private final Wallet wallet;
  private final Pause pause;
  private final ReservationTimings timings;
  private final Clock clock;

  public DepositAddress assign(UUID exchangeId, Asset asset) {
    var giveUpAt = clock.instant().plus(timings.longestWait());
    while (true) {
      try {
        switch (handler.reserve(exchangeId, asset)) {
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
              throw new IllegalStateException("Gave up waiting for the %s Deposit Address of Exchange %s after %s"
                .formatted(asset, exchangeId, timings.longestWait()));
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

  private Optional<DepositAddress> issueInto(DepositAddress slot) {
    String issuedAddress;
    try {
      issuedAddress = wallet.issueDepositAddress(slot.asset());
    } catch (RuntimeException e) {
      releaseAfter(slot, e);
      throw e;
    }
    try {
      return handler.fillIn(slot, issuedAddress);
    } catch (RuntimeException e) {
      releaseAfter(slot, e);
      throw e;
    }
  }

  private void releaseAfter(DepositAddress slot, RuntimeException failure) {
    try {
      handler.release(slot);
    } catch (RuntimeException releaseFailure) {
      log.error("Deposit Address reservation not released; its claim will end instead depositAddressId={}",
        slot.id(), releaseFailure);
      failure.addSuppressed(releaseFailure);
    }
  }
}
