package com.cryptoswap.exchange.infrastructure.db.writeoff;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface WriteOffJpaRepository extends JpaRepository<WriteOffEntity, UUID> {

  Optional<WriteOffEntity> findByPublicId(UUID publicId);

  Optional<WriteOffEntity> findByOrigin(String origin);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<WriteOffEntity> findForUpdateByPublicId(UUID publicId);
}
