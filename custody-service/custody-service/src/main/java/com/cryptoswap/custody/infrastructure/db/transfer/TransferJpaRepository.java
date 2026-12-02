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

  @Query("""
    SELECT t FROM TransferEntity t
    WHERE t.status = :status AND t.acceptedAt < :acceptedBefore AND t.overdueAlertedAt IS NULL
      AND t.overdueAlertAttempts < :maxAttempts
    ORDER BY t.acceptedAt, t.publicId
    """)
  List<TransferEntity> findOverdue(@Param("status") Transfer.Status status,
    @Param("acceptedBefore") Instant acceptedBefore, @Param("maxAttempts") int maxAttempts, Limit limit);

  @Query("""
    SELECT t FROM TransferEntity t
    WHERE t.status = :status AND t.acceptedAt < :acceptedBefore AND t.overdueAlertedAt IS NULL
      AND t.overdueAlertAttempts < :maxAttempts
      AND (t.acceptedAt > :acceptedAfter OR (t.acceptedAt = :acceptedAfter AND t.publicId > :publicIdAfter))
    ORDER BY t.acceptedAt, t.publicId
    """)
  List<TransferEntity> findOverdueAfter(@Param("status") Transfer.Status status,
    @Param("acceptedBefore") Instant acceptedBefore, @Param("maxAttempts") int maxAttempts,
    @Param("acceptedAfter") Instant acceptedAfter, @Param("publicIdAfter") UUID publicIdAfter, Limit limit);
}
