package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DepositAddressRepository {

  Optional<DepositAddress> findById(UUID id);

  Optional<DepositAddress> findByExchangeId(UUID exchangeId);

  Optional<DepositAddress> findByAddress(String address);

  void lockPool(Asset asset);

  Optional<DepositAddress> findFree(Asset asset);

  Optional<DepositAddress> findAbandoned(Asset asset, Instant now);

  long countSlots(Asset asset);

  long countHeld(Asset asset);

  DepositAddress save(DepositAddress depositAddress);

  void delete(DepositAddress depositAddress);
}
