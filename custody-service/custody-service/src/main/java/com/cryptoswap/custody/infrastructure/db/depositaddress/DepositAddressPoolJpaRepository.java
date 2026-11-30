package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DepositAddressPoolJpaRepository extends JpaRepository<DepositAddressPoolEntity, Asset> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("""
    SELECT pool FROM DepositAddressPoolEntity pool
    WHERE pool.asset = :asset
    """)
  Optional<DepositAddressPoolEntity> lockByAsset(@Param("asset") Asset asset);
}
