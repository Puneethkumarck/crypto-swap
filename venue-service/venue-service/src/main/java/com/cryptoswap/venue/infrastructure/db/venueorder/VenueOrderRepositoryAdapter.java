package com.cryptoswap.venue.infrastructure.db.venueorder;

import com.cryptoswap.venue.domain.exceptions.VenueOrderRaceException;
import com.cryptoswap.venue.domain.venueorder.VenueOrderRepository;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import com.cryptoswap.venue.infrastructure.db.venueorder.mapper.VenueOrderEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class VenueOrderRepositoryAdapter implements VenueOrderRepository {

  static final String REFERENCE_CONSTRAINT = "uq_venue_order_reference";

  private final VenueOrderJpaRepository orders;
  private final VenueOrderEntityMapper mapper;

  @Override
  public Optional<VenueOrder> findByPublicId(UUID publicId) {
    return orders.findByPublicId(publicId).map(mapper::toDomain);
  }

  @Override
  public Optional<VenueOrder> findByReference(String idempotencyReference) {
    return orders.findByIdempotencyReference(idempotencyReference).map(mapper::toDomain);
  }

  // Only the reference's constraint is translated: a second delivery of the same request recorded
  // its order first, and the retry will find it.
  @Override
  public VenueOrder save(VenueOrder order) {
    try {
      return mapper.toDomain(orders.saveAndFlush(mapper.toEntity(order)));
    } catch (DataIntegrityViolationException e) {
      if (violates(e, REFERENCE_CONSTRAINT)) {
        throw VenueOrderRaceException.referenceTaken(order.idempotencyReference(), e);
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
