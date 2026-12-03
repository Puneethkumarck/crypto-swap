package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

interface UnassignedDepositViewJpaRepository extends Repository<UnassignedDepositViewEntity, UUID> {

  // Oldest first seen first, then by id, so a page is stable.
  Page<UnassignedDepositViewEntity> findAllByOrderByFirstSeenAtDescIdDesc(Pageable pageable);
}
