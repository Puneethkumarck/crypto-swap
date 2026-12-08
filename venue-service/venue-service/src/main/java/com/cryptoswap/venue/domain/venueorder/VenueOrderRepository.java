package com.cryptoswap.venue.domain.venueorder;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import java.util.Optional;
import java.util.UUID;

public interface VenueOrderRepository {

  Optional<VenueOrder> findByPublicId(UUID publicId);

  Optional<VenueOrder> findByReference(String idempotencyReference);

  VenueOrder save(VenueOrder order);
}
