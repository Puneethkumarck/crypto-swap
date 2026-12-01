package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.infrastructure.db.depositaddress.mapper.DepositAddressEntityMapper;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DepositAddressRepositoryAdapter implements DepositAddressRepository {

  static final String EXCHANGE_ID_CONSTRAINT = "uq_deposit_address_exchange_id";

  private final DepositAddressJpaRepository addresses;
  private final DepositAddressPoolJpaRepository pools;
  private final DepositAddressEntityMapper mapper;
  private final EntityManager entityManager;

  @Override
  public Optional<DepositAddress> findById(UUID id) {
    return addresses.findById(id).map(mapper::toDomain);
  }

  @Override
  public Optional<DepositAddress> findByExchangeId(UUID exchangeId) {
    return addresses.findByExchangeId(exchangeId).map(mapper::toDomain);
  }

  // The column's collation (MySQL's default, case-insensitive) matches an address in any case.
  @Override
  public Optional<DepositAddress> findByAddress(String address) {
    return addresses.findByAddress(address).map(mapper::toDomain);
  }

  // Every write is flushed at once (save, delete), so clearing the persistence context loses
  // nothing; it makes the reads that follow the lock load rows again instead of returning ones
  // read before it, which a concurrent request may have changed while this one waited.
  @Override
  public void lockPool(Asset asset) {
    if (pools.lockByAsset(asset).isEmpty()) {
      throw new IllegalStateException("No Deposit Address pool row for " + asset);
    }
    entityManager.clear();
  }

  @Override
  public Optional<DepositAddress> findFree(Asset asset) {
    return addresses.findFirstByAssetAndExchangeIdIsNullAndAddressIsNotNullOrderByIssuedAtAsc(asset)
      .map(mapper::toDomain);
  }

  @Override
  public Optional<DepositAddress> findAbandoned(Asset asset, Instant now) {
    return addresses.findFirstByAssetAndAddressIsNullAndClaimedUntilLessThanEqualOrderByClaimedUntilAsc(asset, now)
      .map(mapper::toDomain);
  }

  @Override
  public long countSlots(Asset asset) {
    return addresses.countByAsset(asset);
  }

  @Override
  public long countHeld(Asset asset) {
    return addresses.countByAssetAndExchangeIdIsNotNull(asset);
  }

  // Only the Exchange ID's constraint is translated: a duplicate address stays a failure.
  @Override
  public DepositAddress save(DepositAddress depositAddress) {
    try {
      return mapper.toDomain(addresses.saveAndFlush(mapper.toEntity(depositAddress)));
    } catch (DataIntegrityViolationException e) {
      var exchangeId = depositAddress.exchangeId();
      if (exchangeId != null && violates(e, EXCHANGE_ID_CONSTRAINT)) {
        throw ExchangeHoldsDepositAddressException.of(exchangeId, e);
      }
      throw e;
    }
  }

  @Override
  public void delete(DepositAddress depositAddress) {
    addresses.deleteById(depositAddress.id());
    addresses.flush();
  }

  private static boolean violates(DataIntegrityViolationException e, String constraint) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(constraint);
  }
}
