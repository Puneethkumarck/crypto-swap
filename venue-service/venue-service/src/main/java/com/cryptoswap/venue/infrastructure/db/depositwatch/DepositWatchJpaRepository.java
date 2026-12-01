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

  // Ids are time-ordered, so their order is the order the watches were opened in.
  @Query("""
    select w.id from DepositWatchEntity w
    where w.status = :status
    order by w.id asc
    """)
  List<UUID> findIdsByStatus(DepositWatchStatus status, Limit limit);

  @Query("""
    select w.id from DepositWatchEntity w
    where w.status = :status and w.id > :after
    order by w.id asc
    """)
  List<UUID> findIdsByStatusAfter(DepositWatchStatus status, UUID after, Limit limit);
}
