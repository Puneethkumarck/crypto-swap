package com.cryptoswap.custody.infrastructure.db.transfer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface TransferJpaRepository extends JpaRepository<TransferEntity, UUID> {

  Optional<TransferEntity> findByIdempotencyReference(String idempotencyReference);

  Optional<TransferEntity> findByPublicId(UUID publicId);

  List<TransferEntity> findByDepositTransferIdAndDepositAddress(String depositTransferId, String depositAddress);
}
