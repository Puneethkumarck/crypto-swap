package com.cryptoswap.venue.infrastructure.db.depositwatch;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface DepositWatchJpaRepository extends JpaRepository<DepositWatchEntity, UUID> {

  Optional<DepositWatchEntity> findByIdempotencyReference(String idempotencyReference);

  @Query("select w.id from DepositWatchEntity w where w.status = :status order by w.requestedAt asc, w.id asc")
  List<UUID> findIdsByStatus(DepositWatchStatus status, Limit limit);
}
