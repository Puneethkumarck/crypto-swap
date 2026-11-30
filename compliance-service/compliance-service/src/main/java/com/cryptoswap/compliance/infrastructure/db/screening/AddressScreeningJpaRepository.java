package com.cryptoswap.compliance.infrastructure.db.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AddressScreeningJpaRepository extends JpaRepository<AddressScreeningEntity, UUID> {

  Optional<AddressScreeningEntity> findFirstByExchangeIdAndAssetAndAddressAndResultInOrderByScreenedAtAscIdAsc(
    UUID exchangeId, Asset asset, String address, Collection<ScreeningResult> results);

  List<AddressScreeningEntity> findByExchangeIdOrderByScreenedAtAscIdAsc(UUID exchangeId);
}
