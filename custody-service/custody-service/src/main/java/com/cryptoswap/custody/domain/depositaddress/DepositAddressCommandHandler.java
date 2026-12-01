package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.EventHandler;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolCapacities;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Assigned;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.Claimed;
import com.cryptoswap.custody.domain.depositaddress.model.core.Reservation.InProgress;
import com.cryptoswap.custody.domain.depositaddress.model.core.ReservationTimings;
import com.cryptoswap.custody.domain.depositaddress.model.events.AssignDepositAddressCommand;
import com.cryptoswap.custody.domain.depositaddress.model.events.ReleaseDepositAddress;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// The transactional steps of an assignment, keyed by the Exchange ID (ADR-0010). None calls the
// custody vendor: DepositAddressService does, between them, with no transaction open.
// ADR-0004: a slot is reserved for the Exchange and committed before the vendor is asked for an
// address, so every address asked for has a slot and the capacity bounds them at the vendor too.
// READ_COMMITTED: once the pool lock is held, a lookup must see a reservation or assignment that
// a concurrent request committed while this one waited.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositAddressCommandHandler implements EventHandler<ReleaseDepositAddress> {

  private final DepositAddressRepository repository;
  private final PoolCapacities capacities;
  private final ReservationTimings timings;
  private final Clock clock;

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Reservation reserve(AssignDepositAddressCommand command) {
    var exchangeId = command.exchangeId();
    var asset = command.asset();
    var held = repository.findByExchangeId(exchangeId);
    if (held.isPresent() && (held.get().asset() != asset || held.get().isFilled())) {
      return resume(held.get(), exchangeId, asset);
    }
    repository.lockPool(asset);
    var heldMeanwhile = repository.findByExchangeId(exchangeId);
    if (heldMeanwhile.isPresent()) {
      return resume(heldMeanwhile.get(), exchangeId, asset);
    }
    var free = repository.findFree(asset);
    if (free.isPresent()) {
      return new Assigned(assign(free.get(), exchangeId));
    }
    var abandoned = repository.findAbandoned(asset, clock.instant());
    if (abandoned.isPresent()) {
      log.info("Abandoned Deposit Address reservation handed on depositAddressId={} fromExchangeId={} "
        + "exchangeId={} asset={}", abandoned.get().id(), abandoned.get().exchangeId(), exchangeId, asset);
      return new Claimed(claim(abandoned.get(), exchangeId));
    }
    if (isFull(asset)) {
      log.info("Deposit Address pool empty exchangeId={} asset={}", exchangeId, asset);
      throw DepositAddressPoolEmptyException.forAsset(asset);
    }
    var reserved = repository.save(DepositAddress.reserveFor(asset, exchangeId, clock, timings.claim()));
    log.info("Deposit Address slot reserved depositAddressId={} exchangeId={} asset={}", reserved.id(), exchangeId,
      asset);
    return new Claimed(reserved);
  }

  // Writes the address the vendor issued into the Exchange's reservation. Empty when the slot is
  // no longer that reservation (its claim ended and it was handed on, released or filled): the
  // address is then kept free while the pool has room, and the assignment starts again.
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Optional<DepositAddress> fillIn(DepositAddress slot, String issuedAddress) {
    var asset = slot.asset();
    var exchangeId = Objects.requireNonNull(slot.exchangeId(), "a reserved slot has an Exchange");
    repository.lockPool(asset);
    var current = repository.findById(slot.id()).filter(found -> found.isReservedFor(exchangeId));
    if (current.isPresent()) {
      var filled = repository.save(current.get().fillIn(issuedAddress, clock));
      log.info("Deposit Address assigned exchangeId={} asset={} depositAddressId={}", exchangeId, asset, filled.id());
      return Optional.of(filled);
    }
    if (isFull(asset)) {
      log.warn("Deposit Address slot lost while the vendor issued an address and the pool is full; the address "
        + "is not recorded depositAddressId={} exchangeId={} asset={}", slot.id(), exchangeId, asset);
    } else {
      var added = DepositAddress.createNew(asset, issuedAddress, clock);
      repository.save(added);
      log.warn("Deposit Address slot lost while the vendor issued an address; the address is kept free "
        + "depositAddressId={} exchangeId={} asset={}", added.id(), exchangeId, asset);
    }
    return Optional.empty();
  }

  // Frees a reservation whose vendor call or fill failed, if it is still that reservation.
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void release(DepositAddress slot) {
    var exchangeId = Objects.requireNonNull(slot.exchangeId(), "a reserved slot has an Exchange");
    repository.findById(slot.id()).filter(found -> found.isReservedFor(exchangeId)).ifPresent(reserved -> {
      repository.delete(reserved);
      log.info("Deposit Address reservation released depositAddressId={} exchangeId={} asset={}", reserved.id(),
        exchangeId, reserved.asset());
    });
  }

  // Returns the address the Exchange holds to the pool. A slot the Exchange no longer holds (released
  // already, assigned to another Exchange since) or that is still a reservation is left alone, so a
  // redelivered release changes nothing. Under the pool lock, as an assignment of the Asset is.
  @Override
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void handle(ReleaseDepositAddress request) {
    var exchangeId = request.exchangeId();
    var held = repository.findByExchangeId(exchangeId).filter(slot -> slot.isHeldBy(exchangeId));
    if (held.isEmpty()) {
      log.info("No Deposit Address to release exchangeId={}", exchangeId);
      return;
    }
    repository.lockPool(held.get().asset());
    repository.findById(held.get().id()).filter(slot -> slot.isHeldBy(exchangeId)).ifPresent(slot -> {
      var released = repository.save(slot.release());
      log.info("Deposit Address released exchangeId={} asset={} depositAddressId={}", exchangeId, released.asset(),
        released.id());
    });
  }

  private Reservation resume(DepositAddress held, UUID exchangeId, Asset asset) {
    if (held.asset() != asset) {
      log.info("Exchange holds a Deposit Address for another Asset exchangeId={} held={} asked={}", exchangeId,
        held.asset(), asset);
      throw IdempotencyException.exchangeHoldsAnotherAsset(exchangeId, held.asset(), asset);
    }
    if (held.isFilled()) {
      log.info("Deposit Address already held exchangeId={} asset={} depositAddressId={}", exchangeId, asset,
        held.id());
      return new Assigned(held);
    }
    var claimedUntil = held.claimedUntil();
    if (claimedUntil != null && held.isClaimedAt(clock.instant())) {
      return new InProgress(claimedUntil);
    }
    log.info("Abandoned Deposit Address reservation claimed again depositAddressId={} exchangeId={} asset={}",
      held.id(), exchangeId, asset);
    return new Claimed(claim(held, exchangeId));
  }

  private DepositAddress claim(DepositAddress slot, UUID exchangeId) {
    return repository.save(slot.claimFor(exchangeId, clock, timings.claim()));
  }

  private DepositAddress assign(DepositAddress free, UUID exchangeId) {
    var assigned = free.assignTo(exchangeId, clock);
    log.info("Deposit Address assigned exchangeId={} asset={} depositAddressId={}", exchangeId, assigned.asset(),
      assigned.id());
    return repository.save(assigned);
  }

  private boolean isFull(Asset asset) {
    return repository.countSlots(asset) >= capacities.capacityOf(asset);
  }
}
