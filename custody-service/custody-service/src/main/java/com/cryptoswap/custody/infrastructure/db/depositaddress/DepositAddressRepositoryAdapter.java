package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.infrastructure.db.depositaddress.mapper.DepositAddressEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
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

  @Override
  public Optional<DepositAddress> findByExchangeId(UUID exchangeId) {
    return addresses.findByExchangeId(exchangeId).map(mapper::toDomain);
  }

  @Override
  public void lockPool(Asset asset) {
    if (pools.lockByAsset(asset).isEmpty()) {
      throw new IllegalStateException("No Deposit Address pool row for " + asset);
    }
  }

  @Override
  public Optional<DepositAddress> findFree(Asset asset) {
    return addresses.findFirstByAssetAndExchangeIdIsNullOrderByIssuedAtAsc(asset).map(mapper::toDomain);
  }

  @Override
  public long countIssued(Asset asset) {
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

  private static boolean violates(DataIntegrityViolationException e, String constraint) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(constraint);
  }
}
