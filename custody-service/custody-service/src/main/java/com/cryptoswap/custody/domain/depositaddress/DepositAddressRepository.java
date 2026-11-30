package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import java.util.Optional;
import java.util.UUID;

public interface DepositAddressRepository {

  Optional<DepositAddress> findByExchangeId(UUID exchangeId);

  // Holds the Asset's pool until the transaction ends, so its assignments run one at a time.
  void lockPool(Asset asset);

  Optional<DepositAddress> findFree(Asset asset);

  long countIssued(Asset asset);

  long countHeld(Asset asset);

  DepositAddress save(DepositAddress depositAddress);
}
