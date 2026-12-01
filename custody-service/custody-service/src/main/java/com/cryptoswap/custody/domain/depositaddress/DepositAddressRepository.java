package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DepositAddressRepository {

  Optional<DepositAddress> findById(UUID id);

  // The Exchange's slot: its address, or its reservation while the address is asked for.
  Optional<DepositAddress> findByExchangeId(UUID exchangeId);

  // The slot holding the address, in any Asset: the ERC-20 Assets share Ethereum's addresses.
  // An Ethereum address in another letter case is the same address.
  Optional<DepositAddress> findByAddress(String address);

  // Holds the Asset's pool until the transaction ends, so its assignments run one at a time.
  // Reads after it see rows as committed when the lock was granted, not as read before it.
  void lockPool(Asset asset);

  // The longest-free address of the Asset that no Exchange holds.
  Optional<DepositAddress> findFree(Asset asset);

  // A reservation of the Asset with no address whose claim ended at or before now.
  Optional<DepositAddress> findAbandoned(Asset asset, Instant now);

  // Every slot of the Asset: reserved, free and held.
  long countSlots(Asset asset);

  // The Asset's slots an Exchange holds or has reserved.
  long countHeld(Asset asset);

  DepositAddress save(DepositAddress depositAddress);

  void delete(DepositAddress depositAddress);
}
