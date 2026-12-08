package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

interface UnassignedDepositViewJpaRepository extends Repository<UnassignedDepositViewEntity, UUID> {

  Page<UnassignedDepositViewEntity> findAllByOrderByFirstSeenAtDescIdDesc(Pageable pageable);
}
