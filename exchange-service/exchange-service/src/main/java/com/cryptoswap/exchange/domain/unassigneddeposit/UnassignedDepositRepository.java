package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.UnassignedDepositPage;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.query.ListUnassignedDepositsQuery;
import java.util.Optional;
import java.util.UUID;

public interface UnassignedDepositRepository {

  Optional<UnassignedDeposit> findByPublicId(UUID publicId);

  Optional<UnassignedDeposit> findByKey(String key);

  Optional<UnassignedDeposit> getAndLock(UUID publicId);

  UnassignedDepositPage findAll(ListUnassignedDepositsQuery query);

  UnassignedDeposit save(UnassignedDeposit deposit);
}
