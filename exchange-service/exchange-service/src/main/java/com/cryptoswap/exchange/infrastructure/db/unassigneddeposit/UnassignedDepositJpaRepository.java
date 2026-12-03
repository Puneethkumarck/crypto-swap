package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface UnassignedDepositJpaRepository extends JpaRepository<UnassignedDepositEntity, UUID> {

  Optional<UnassignedDepositEntity> findByPublicId(UUID publicId);

  Optional<UnassignedDepositEntity> findByDepositKey(String depositKey);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<UnassignedDepositEntity> findForUpdateByPublicId(UUID publicId);
}
