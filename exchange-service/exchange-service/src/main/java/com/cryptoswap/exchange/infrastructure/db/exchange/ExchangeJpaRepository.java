package com.cryptoswap.exchange.infrastructure.db.exchange;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ExchangeJpaRepository extends JpaRepository<ExchangeEntity, UUID> {

  Optional<ExchangeEntity> findByPublicId(UUID publicId);

  boolean existsByPublicId(UUID publicId);

  long countByCreationIpKey(String creationIpKey);
}
