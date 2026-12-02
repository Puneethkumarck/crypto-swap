package com.cryptoswap.venue.infrastructure.db.withdrawal;

import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface WithdrawalJpaRepository extends JpaRepository<WithdrawalEntity, UUID> {

  Optional<WithdrawalEntity> findByPublicId(UUID publicId);

  Optional<WithdrawalEntity> findByIdempotencyReference(String idempotencyReference);

  // Ids are time-ordered, so their order is the order the withdrawals were requested in.
  @Query("""
    select w.id from WithdrawalEntity w
    where w.status = :status
    order by w.id asc
    """)
  List<UUID> findIdsByStatus(Withdrawal.Status status, Limit limit);

  @Query("""
    select w.id from WithdrawalEntity w
    where w.status = :status and w.id > :after
    order by w.id asc
    """)
  List<UUID> findIdsByStatusAfter(Withdrawal.Status status, UUID after, Limit limit);
}
