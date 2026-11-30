package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressRepository;
import com.cryptoswap.custody.domain.depositaddress.model.DepositAddress;
import com.cryptoswap.custody.infrastructure.db.depositaddress.mapper.DepositAddressEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DepositAddressRepositoryAdapter implements DepositAddressRepository {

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

  @Override
  public DepositAddress save(DepositAddress depositAddress) {
    return mapper.toDomain(addresses.saveAndFlush(mapper.toEntity(depositAddress)));
  }
}
