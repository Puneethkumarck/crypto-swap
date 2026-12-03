package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositPage;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import java.util.Optional;
import java.util.UUID;

public interface UnassignedDepositRepository {

  Optional<UnassignedDeposit> findByPublicId(UUID publicId);

  // The deposit whose key (UnassignedDeposit.keyOf) this is.
  Optional<UnassignedDeposit> findByKey(String key);

  // The deposit, locked against every other change until the caller's transaction ends.
  Optional<UnassignedDeposit> getAndLock(UUID publicId);

  // A page of every unassigned deposit, oldest first seen first.
  UnassignedDepositPage findAll(ListUnassignedDepositsQuery query);

  // Throws ConcurrentChangeException when another change to the same deposit was kept first, or two first
  // notifications of it were saved at once.
  UnassignedDeposit save(UnassignedDeposit deposit);
}
