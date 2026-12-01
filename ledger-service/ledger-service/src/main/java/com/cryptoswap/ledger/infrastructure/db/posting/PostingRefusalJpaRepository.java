package com.cryptoswap.ledger.infrastructure.db.posting;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PostingRefusalJpaRepository extends JpaRepository<PostingRefusalEntity, UUID> {

  Optional<PostingRefusalEntity> findByReference(String reference);
}
