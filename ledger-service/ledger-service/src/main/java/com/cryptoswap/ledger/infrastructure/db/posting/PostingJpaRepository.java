package com.cryptoswap.ledger.infrastructure.db.posting;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface PostingJpaRepository extends JpaRepository<PostingEntity, UUID> {

  Optional<PostingEntity> findByReference(String reference);

  Page<PostingEntity> findByExchangeId(UUID exchangeId, Pageable pageable);
}
