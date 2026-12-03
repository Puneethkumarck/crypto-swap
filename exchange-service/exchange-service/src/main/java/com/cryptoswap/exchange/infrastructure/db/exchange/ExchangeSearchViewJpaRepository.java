package com.cryptoswap.exchange.infrastructure.db.exchange;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;

// The search reads the view with one predicate per filter given (ExchangeSearchSpecifications).
interface ExchangeSearchViewJpaRepository
  extends
    Repository<ExchangeSearchViewEntity, UUID>,
    JpaSpecificationExecutor<ExchangeSearchViewEntity> {
}
