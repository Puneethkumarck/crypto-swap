package com.cryptoswap.exchange.infrastructure.db.exchange;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;

interface ExchangeSearchViewJpaRepository
  extends
    Repository<ExchangeSearchViewEntity, UUID>,
    JpaSpecificationExecutor<ExchangeSearchViewEntity> {
}
