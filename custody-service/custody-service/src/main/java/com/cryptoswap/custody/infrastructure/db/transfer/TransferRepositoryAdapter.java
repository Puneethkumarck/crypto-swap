package com.cryptoswap.custody.infrastructure.db.transfer;

import com.cryptoswap.custody.domain.exceptions.DepositReturnedException;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.TransferRepository;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.infrastructure.db.transfer.mapper.TransferEntityMapper;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TransferRepositoryAdapter implements TransferRepository {

  static final String REFERENCE_CONSTRAINT = "uq_transfer_reference";
  static final String RETURNED_DEPOSIT_CONSTRAINT = "uq_transfer_returned_deposit";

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

  // A vendor transfer ID or a transaction hash names at most one send, so the first is taken.
  @Override
  public Optional<Transfer> findBySentReference(String reference) {
    return transfers.findBySentReference(reference).stream().findFirst().map(mapper::toDomain);
  }

  // Ordered by acceptedAt, then publicId, so the page after a transfer starts just past it.
  @Override
  public List<Transfer> findOverdue(Instant acceptedBefore, int maxAttempts, @Nullable Transfer after, int limit) {
    var acceptedAfter = after == null ? null : after.acceptedAt();
    var page = after == null || acceptedAfter == null
      ? transfers.findOverdue(Transfer.Status.SEND_COMPLETED, acceptedBefore, maxAttempts, Limit.of(limit))
      : transfers.findOverdueAfter(Transfer.Status.SEND_COMPLETED, acceptedBefore, maxAttempts, acceptedAfter,
        after.publicId(), Limit.of(limit));
    return page.stream().map(mapper::toDomain).toList();
  }

  // Two constraints are translated: the reference's, when a second delivery of the same request
  // recorded its transfer first, and the returned deposit's, when another return holds the
  // deposit. Under JPA a duplicate key arrives as a plain DataIntegrityViolationException
  // (learnings, #19).
  @Override
  public Transfer save(Transfer transfer) {
    try {
      return mapper.toDomain(transfers.saveAndFlush(mapper.toEntity(transfer)));
    } catch (DataIntegrityViolationException e) {
      if (violates(e, REFERENCE_CONSTRAINT)) {
        throw TransferRaceException.referenceTaken(transfer.idempotencyReference(), e);
      }
      if (violates(e, RETURNED_DEPOSIT_CONSTRAINT)) {
        throw DepositReturnedException.of(Objects.requireNonNull(transfer.depositTransferId(), "depositTransferId"),
          Objects.requireNonNull(transfer.depositAddress(), "depositAddress"), e);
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
