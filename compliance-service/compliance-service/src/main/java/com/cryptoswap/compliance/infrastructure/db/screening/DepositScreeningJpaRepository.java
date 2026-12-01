package com.cryptoswap.compliance.infrastructure.db.screening;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DepositScreeningJpaRepository extends JpaRepository<DepositScreeningEntity, UUID> {

  Optional<DepositScreeningEntity> findByReference(String reference);

  List<DepositScreeningEntity> findByExchangeIdOrderByScreenedAtAscIdAsc(UUID exchangeId);
}
