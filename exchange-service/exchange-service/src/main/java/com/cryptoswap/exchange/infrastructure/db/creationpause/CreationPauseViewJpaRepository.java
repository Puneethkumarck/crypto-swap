package com.cryptoswap.exchange.infrastructure.db.creationpause;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

interface CreationPauseViewJpaRepository extends Repository<CreationPauseViewEntity, UUID> {

  Page<CreationPauseViewEntity> findAllByOrderByScopeOrderAscScopeAsc(Pageable pageable);
}
