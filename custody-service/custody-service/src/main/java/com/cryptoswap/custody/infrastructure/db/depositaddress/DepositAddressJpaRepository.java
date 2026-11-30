package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepositAddressJpaRepository extends JpaRepository<DepositAddressEntity, UUID> {

  Optional<DepositAddressEntity> findByExchangeId(UUID exchangeId);

  Optional<DepositAddressEntity> findFirstByAssetAndExchangeIdIsNullOrderByIssuedAtAsc(Asset asset);

  long countByAsset(Asset asset);

  long countByAssetAndExchangeIdIsNotNull(Asset asset);
}
