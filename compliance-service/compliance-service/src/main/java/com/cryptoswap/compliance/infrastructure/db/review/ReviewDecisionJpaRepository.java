package com.cryptoswap.compliance.infrastructure.db.review;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ReviewDecisionJpaRepository extends JpaRepository<ReviewDecisionEntity, UUID> {

  Optional<ReviewDecisionEntity> findByExchangeIdAndIdempotencyKey(UUID exchangeId, String idempotencyKey);

  List<ReviewDecisionEntity> findByExchangeIdOrderByDecidedAtAscIdAsc(UUID exchangeId);
}
