package com.cryptoswap.compliance.infrastructure.db;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AddressScreeningJpaRepository extends JpaRepository<AddressScreeningEntity, UUID> {

  Optional<AddressScreeningEntity> findFirstByExchangeIdAndAssetAndAddressOrderByScreenedAtDescIdDesc(
    UUID exchangeId, Asset asset, String address);

  List<AddressScreeningEntity> findByExchangeIdOrderByScreenedAtAscIdAsc(UUID exchangeId);
}
