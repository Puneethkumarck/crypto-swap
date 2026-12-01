package com.cryptoswap.venue.infrastructure.db.venueorder;

import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.jspecify.annotations.Nullable;

// One row of a Venue Order's status history. The time is stored as an instant; the domain reads
// it back in UTC.
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class VenueOrderStatusHistoryEmbeddable {

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private VenueOrder.@Nullable Status status;

  @Column(name = "changed_at", nullable = false)
  private @Nullable Instant changedAt;

  @Column(name = "changed_by", nullable = false, length = 64)
  private @Nullable String changedBy;

  @Column(name = "reason", length = 255)
  private @Nullable String reason;
}
