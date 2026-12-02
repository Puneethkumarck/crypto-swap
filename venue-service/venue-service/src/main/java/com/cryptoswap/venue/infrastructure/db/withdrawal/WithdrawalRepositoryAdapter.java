package com.cryptoswap.venue.infrastructure.db.withdrawal;

import com.cryptoswap.venue.domain.exceptions.WithdrawalRaceException;
import com.cryptoswap.venue.domain.withdrawal.WithdrawalRepository;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import com.cryptoswap.venue.infrastructure.db.withdrawal.mapper.WithdrawalEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WithdrawalRepositoryAdapter implements WithdrawalRepository {

  static final String REFERENCE_CONSTRAINT = "uq_venue_withdrawal_reference";

  private final WithdrawalJpaRepository withdrawals;
  private final WithdrawalEntityMapper mapper;

  @Override
  public Optional<Withdrawal> findById(UUID id) {
    return withdrawals.findById(id).map(mapper::toDomain);
  }

  @Override
  public Optional<Withdrawal> findByPublicId(UUID publicId) {
    return withdrawals.findByPublicId(publicId).map(mapper::toDomain);
  }

  @Override
  public Optional<Withdrawal> findByReference(String idempotencyReference) {
    return withdrawals.findByIdempotencyReference(idempotencyReference).map(mapper::toDomain);
  }

  @Override
  public List<UUID> findAwaitingConfirmationAfter(@Nullable UUID after, int limit) {
    return after == null
      ? withdrawals.findIdsByStatus(Withdrawal.Status.CONFIRMATION_TRIGGERED, Limit.of(limit))
      : withdrawals.findIdsByStatusAfter(Withdrawal.Status.CONFIRMATION_TRIGGERED, after, Limit.of(limit));
  }

  // Only the reference's constraint is translated: a second delivery of the same request recorded
  // its withdrawal first, and the retry will find it.
  @Override
  public Withdrawal save(Withdrawal withdrawal) {
    try {
      return mapper.toDomain(withdrawals.saveAndFlush(mapper.toEntity(withdrawal)));
    } catch (DataIntegrityViolationException e) {
      if (violates(e, REFERENCE_CONSTRAINT)) {
        throw WithdrawalRaceException.referenceTaken(withdrawal.idempotencyReference(), e);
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
