package com.cryptoswap.custody.infrastructure.db.transfer;

import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.TransferRepository;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.infrastructure.db.transfer.mapper.TransferEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TransferRepositoryAdapter implements TransferRepository {

  static final String REFERENCE_CONSTRAINT = "uq_transfer_reference";

  private final TransferJpaRepository transfers;
  private final TransferEntityMapper mapper;

  @Override
  public Optional<Transfer> findByReference(String idempotencyReference) {
    return transfers.findByIdempotencyReference(idempotencyReference).map(mapper::toDomain);
  }

  @Override
  public Optional<Transfer> findByPublicId(UUID publicId) {
    return transfers.findByPublicId(publicId).map(mapper::toDomain);
  }

  // The column's collation (MySQL's default, case-insensitive) matches an address in any case.
  @Override
  public List<Transfer> findReturnsOf(String depositTransferId, String depositAddress) {
    return transfers.findByDepositTransferIdAndDepositAddress(depositTransferId, depositAddress).stream()
      .map(mapper::toDomain)
      .toList();
  }

  // Only the reference's constraint is translated: a second delivery of the same request recorded
  // its transfer first, and the retry will find it. Under JPA a duplicate key arrives as a plain
  // DataIntegrityViolationException (learnings, #19).
  @Override
  public Transfer save(Transfer transfer) {
    try {
      return mapper.toDomain(transfers.saveAndFlush(mapper.toEntity(transfer)));
    } catch (DataIntegrityViolationException e) {
      if (violates(e, REFERENCE_CONSTRAINT)) {
        throw TransferRaceException.referenceTaken(transfer.idempotencyReference(), e);
      }
      throw e;
    }
  }

  private static boolean violates(DataIntegrityViolationException e, String constraint) {
    return e.getCause() instanceof ConstraintViolationException violation
      && violation.getConstraintName() != null
      && violation.getConstraintName().toLowerCase(Locale.ROOT).endsWith(constraint);
  }
}
