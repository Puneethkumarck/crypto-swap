package com.cryptoswap.venue.infrastructure.db.venueorder;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface VenueOrderJpaRepository extends JpaRepository<VenueOrderEntity, UUID> {

  Optional<VenueOrderEntity> findByPublicId(UUID publicId);

  Optional<VenueOrderEntity> findByIdempotencyReference(String idempotencyReference);
}
