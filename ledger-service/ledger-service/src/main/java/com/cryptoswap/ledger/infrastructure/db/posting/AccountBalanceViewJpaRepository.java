package com.cryptoswap.ledger.infrastructure.db.posting;

import org.springframework.data.jpa.repository.JpaRepository;

interface AccountBalanceViewJpaRepository
  extends
    JpaRepository<AccountBalanceViewEntity, AccountBalanceViewEntity.Key> {
}
