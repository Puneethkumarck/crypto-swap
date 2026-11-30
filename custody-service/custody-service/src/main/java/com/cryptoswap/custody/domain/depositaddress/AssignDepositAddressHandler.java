package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolCapacities;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// The transactional steps of an assignment, keyed by the Exchange ID (ADR-0010). Each runs
// under the Asset's pool lock and never calls the custody vendor: DepositAddressService does,
// between them, with no transaction open.
// READ_COMMITTED: once the pool lock is held, a lookup must see an assignment that a concurrent
// request for the same Exchange ID committed while this one waited.
@Slf4j
@Service
@RequiredArgsConstructor
public class AssignDepositAddressHandler {

  private final DepositAddressRepository repository;
  private final PoolCapacities capacities;
  private final Clock clock;

  // The Exchange's address, or a free one assigned to it; empty when the pool must grow first.
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Optional<DepositAddress> assignFromPool(UUID exchangeId, Asset asset) {
    var held = repository.findByExchangeId(exchangeId);
    if (held.isPresent()) {
      return Optional.of(replay(held.get(), exchangeId, asset));
    }
    repository.lockPool(asset);
    var heldMeanwhile = repository.findByExchangeId(exchangeId);
    if (heldMeanwhile.isPresent()) {
      return Optional.of(replay(heldMeanwhile.get(), exchangeId, asset));
    }
    var free = repository.findFree(asset);
    if (free.isPresent()) {
      return Optional.of(assign(free.get(), exchangeId));
    }
    if (isFull(asset)) {
      throw poolEmpty(exchangeId, asset);
    }
    log.info("Deposit Address pool must grow exchangeId={} asset={}", exchangeId, asset);
    return Optional.empty();
  }

  // Records an address the vendor issued while the pool still has room, then assigns as above.
  // A refusal for another Asset keeps the new address in the pool.
  @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = IdempotencyException.class)
  public DepositAddress addToPoolAndAssign(UUID exchangeId, Asset asset, String issuedAddress) {
    repository.lockPool(asset);
    if (isFull(asset)) {
      log.warn("Deposit Address pool filled while the vendor issued an address; it is not recorded "
        + "exchangeId={} asset={}", exchangeId, asset);
    } else {
      var added = DepositAddress.createNew(asset, issuedAddress, clock);
      repository.save(added);
      log.info("Deposit Address added to the pool depositAddressId={} asset={}", added.id(), asset);
    }
    var held = repository.findByExchangeId(exchangeId);
    if (held.isPresent()) {
      return replay(held.get(), exchangeId, asset);
    }
    var free = repository.findFree(asset).orElseThrow(() -> poolEmpty(exchangeId, asset));
    return assign(free, exchangeId);
  }

  // The address a concurrent request gave the Exchange, if it is for this Asset.
  @Transactional(readOnly = true)
  public DepositAddress heldBy(UUID exchangeId, Asset asset) {
    var held = repository.findByExchangeId(exchangeId)
      .orElseThrow(() -> new IllegalStateException("Exchange %s holds no Deposit Address".formatted(exchangeId)));
    return replay(held, exchangeId, asset);
  }

  private DepositAddress assign(DepositAddress free, UUID exchangeId) {
    var assigned = free.assignTo(exchangeId, clock);
    log.info("Deposit Address assigned exchangeId={} asset={} depositAddressId={}", exchangeId, assigned.asset(),
      assigned.id());
    return repository.save(assigned);
  }

  private boolean isFull(Asset asset) {
    return repository.countIssued(asset) >= capacities.capacityOf(asset);
  }

  private DepositAddressPoolEmptyException poolEmpty(UUID exchangeId, Asset asset) {
    log.info("Deposit Address pool empty exchangeId={} asset={}", exchangeId, asset);
    return DepositAddressPoolEmptyException.forAsset(asset);
  }

  private DepositAddress replay(DepositAddress held, UUID exchangeId, Asset asset) {
    if (held.asset() != asset) {
      throw IdempotencyException.exchangeHoldsAnotherAsset(exchangeId, held.asset(), asset);
    }
    log.info("Deposit Address already held exchangeId={} asset={} depositAddressId={}", exchangeId, asset,
      held.id());
    return held;
  }
}
