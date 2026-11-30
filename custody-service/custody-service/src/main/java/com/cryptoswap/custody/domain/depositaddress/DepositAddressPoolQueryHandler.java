package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddressPool;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolCapacities;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DepositAddressPoolQueryHandler {

  private final DepositAddressRepository repository;
  private final PoolCapacities capacities;

  @Transactional(readOnly = true)
  public DepositAddressPool poolOf(Asset asset) {
    return DepositAddressPool.of(asset, capacities.capacityOf(asset), repository.countHeld(asset));
  }
}
