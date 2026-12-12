package com.cryptoswap.compliance.infrastructure.db.screening;

import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AddressScreeningJpaRepository extends JpaRepository<AddressScreeningEntity, UUID> {

  Optional<AddressScreeningEntity> findFirstByReferenceAndResultInOrderByScreenedAtAscIdAsc(String reference,
    Collection<ScreeningResult> results);

  Optional<AddressScreeningEntity> findFirstByReferenceOrderByScreenedAtAscIdAsc(String reference);

  List<AddressScreeningEntity> findByExchangeIdOrderByScreenedAtAscIdAsc(UUID exchangeId);
}
