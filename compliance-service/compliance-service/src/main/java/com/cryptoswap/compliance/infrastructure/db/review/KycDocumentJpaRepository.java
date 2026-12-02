package com.cryptoswap.compliance.infrastructure.db.review;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface KycDocumentJpaRepository extends JpaRepository<KycDocumentEntity, UUID> {

  Optional<KycDocumentEntity> findByExchangeIdAndIdempotencyKey(UUID exchangeId, String idempotencyKey);

  List<KycDocumentEntity> findByExchangeIdOrderByLinkedAtAscIdAsc(UUID exchangeId);
}
