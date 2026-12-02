package com.cryptoswap.custody.infrastructure.db.deposit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DepositJpaRepository extends JpaRepository<DepositEntity, UUID> {

  Optional<DepositEntity> findByTransferIdAndAddress(String transferId, String address);

  List<DepositEntity> findByTransferIdOrderByAddress(String transferId);
}
