package com.cryptoswap.venue.infrastructure.db.depositwatch;

import com.cryptoswap.venue.domain.depositwatch.DepositWatchRepository;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatchStatus;
import com.cryptoswap.venue.domain.exceptions.DepositWatchRaceException;
import com.cryptoswap.venue.infrastructure.db.depositwatch.mapper.DepositWatchEntityMapper;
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
public class DepositWatchRepositoryAdapter implements DepositWatchRepository {

  static final String REFERENCE_CONSTRAINT = "uq_deposit_watch_reference";

  private final DepositWatchJpaRepository watches;
  private final DepositWatchEntityMapper mapper;

  @Override
  public Optional<DepositWatch> findById(UUID id) {
    return watches.findById(id).map(mapper::toDomain);
  }

  @Override
  public Optional<DepositWatch> findByReference(String idempotencyReference) {
    return watches.findByIdempotencyReference(idempotencyReference).map(mapper::toDomain);
  }

  @Override
  public List<UUID> findWatchingAfter(@Nullable UUID after, int limit) {
    return after == null
      ? watches.findIdsByStatus(DepositWatchStatus.WATCHING, Limit.of(limit))
      : watches.findIdsByStatusAfter(DepositWatchStatus.WATCHING, after, Limit.of(limit));
  }

  // Only the reference's constraint is translated: a second delivery of the same request recorded
  // its watch first, and the retry will find it.
  @Override
  public DepositWatch save(DepositWatch watch) {
    try {
      return mapper.toDomain(watches.saveAndFlush(mapper.toEntity(watch)));
    } catch (DataIntegrityViolationException e) {
      if (violates(e, REFERENCE_CONSTRAINT)) {
        throw DepositWatchRaceException.referenceTaken(watch.idempotencyReference(), e);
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
