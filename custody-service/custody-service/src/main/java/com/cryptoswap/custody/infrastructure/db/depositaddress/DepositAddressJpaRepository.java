package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DepositAddressJpaRepository extends JpaRepository<DepositAddressEntity, UUID> {

  Optional<DepositAddressEntity> findByExchangeId(UUID exchangeId);

  Optional<DepositAddressEntity> findByAddress(String address);

  Optional<DepositAddressEntity> findFirstByAssetAndExchangeIdIsNullAndAddressIsNotNullOrderByIssuedAtAsc(
    Asset asset);

  Optional<DepositAddressEntity> findFirstByAssetAndAddressIsNullAndClaimedUntilLessThanEqualOrderByClaimedUntilAsc(
    Asset asset, Instant now);

  long countByAsset(Asset asset);

  long countByAssetAndExchangeIdIsNotNull(Asset asset);
}
