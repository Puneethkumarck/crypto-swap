package com.cryptoswap.custody.infrastructure.db.transfer;

import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface TransferJpaRepository extends JpaRepository<TransferEntity, UUID> {

  Optional<TransferEntity> findByIdempotencyReference(String idempotencyReference);

  Optional<TransferEntity> findByPublicId(UUID publicId);

  List<TransferEntity> findByDepositTransferIdAndDepositAddress(String depositTransferId, String depositAddress);

  @Query("""
    SELECT t FROM TransferEntity t
    WHERE t.vendorTransferId = :reference OR t.transactionHash = :reference
    """)
  List<TransferEntity> findBySentReference(@Param("reference") String reference);

  List<TransferEntity> findByStatusAndAcceptedAtBeforeAndOverdueAlertedAtIsNullOrderByAcceptedAt(Transfer.Status status,
    Instant acceptedBefore, Limit limit);
}
