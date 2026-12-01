package com.cryptoswap.ledger.infrastructure.db.posting;

import org.springframework.data.jpa.repository.JpaRepository;

interface PostingReferenceJpaRepository extends JpaRepository<PostingReferenceEntity, String> {
}
