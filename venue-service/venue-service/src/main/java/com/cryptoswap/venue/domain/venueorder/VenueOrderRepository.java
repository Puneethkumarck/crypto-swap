package com.cryptoswap.venue.domain.venueorder;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import java.util.Optional;
import java.util.UUID;

public interface VenueOrderRepository {

  Optional<VenueOrder> findByPublicId(UUID publicId);

  Optional<VenueOrder> findByReference(String idempotencyReference);

  // Throws VenueOrderRaceException when another order took the reference meanwhile, and Spring's
  // OptimisticLockingFailureException when the order changed since it was read.
  VenueOrder save(VenueOrder order);
}
