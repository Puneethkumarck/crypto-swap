package com.cryptoswap.exchange.infrastructure.db.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CreationPauseJpaRepository extends JpaRepository<CreationPauseEntity, UUID> {

  Optional<CreationPauseEntity> findByScope(String scope);

  List<CreationPauseEntity> findByScopeIn(Collection<String> scopes);

  List<CreationPauseEntity> findByStatus(CreationPause.Status status);
}
