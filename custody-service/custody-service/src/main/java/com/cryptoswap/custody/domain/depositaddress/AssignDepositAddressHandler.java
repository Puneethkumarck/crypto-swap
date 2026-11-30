package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.DepositAddress;
import com.cryptoswap.custody.domain.depositaddress.model.PoolCapacities;
import com.cryptoswap.custody.domain.exceptions.DepositAddressPoolEmptyException;
import com.cryptoswap.custody.domain.exceptions.IdempotencyException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// The one synchronous state change between services (ADR-0010), keyed by the Exchange ID.
@Slf4j
@Service
@RequiredArgsConstructor
public class AssignDepositAddressHandler {

  private final DepositAddressRepository repository;
  private final Wallet wallet;
  private final PoolCapacities capacities;
  private final Clock clock;

  // READ_COMMITTED: once the pool lock is held, the second lookup must see an assignment that
  // a concurrent request for the same Exchange ID committed while this one waited.
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public DepositAddress assign(UUID exchangeId, Asset asset) {
    var held = repository.findByExchangeId(exchangeId);
    if (held.isPresent()) {
      return replay(held.get(), exchangeId, asset);
    }
    repository.lockPool(asset);
    var heldMeanwhile = repository.findByExchangeId(exchangeId);
    if (heldMeanwhile.isPresent()) {
      return replay(heldMeanwhile.get(), exchangeId, asset);
    }
    var assigned = freeOrNewAddress(asset).assignTo(exchangeId, clock);
    log.info("Assigning {} Deposit Address {} to Exchange {}", asset, assigned.id(), exchangeId);
    return repository.save(assigned);
  }

  private DepositAddress replay(DepositAddress held, UUID exchangeId, Asset asset) {
    if (held.asset() != asset) {
      throw IdempotencyException.exchangeHoldsAnotherAsset(exchangeId, held.asset(), asset);
    }
    log.info("Exchange {} already holds {} Deposit Address {}", exchangeId, asset, held.id());
    return held;
  }

  private DepositAddress freeOrNewAddress(Asset asset) {
    Optional<DepositAddress> free = repository.findFree(asset);
    if (free.isPresent()) {
      return free.get();
    }
    if (repository.countIssued(asset) >= capacities.capacityOf(asset)) {
      log.info("The {} Deposit Address pool is empty", asset);
      throw DepositAddressPoolEmptyException.forAsset(asset);
    }
    return DepositAddress.issue(asset, wallet.issueDepositAddress(asset), clock);
  }
}
