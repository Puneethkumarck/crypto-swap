package com.cryptoswap.exchange.infrastructure.db.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.jspecify.annotations.Nullable;

// One row of a creation pause's history. The time is stored as an instant; the domain reads it back in
// UTC.
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class StatusHistoryEmbeddable {

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private CreationPause.@Nullable Status status;

  @Column(name = "changed_at", nullable = false)
  private @Nullable Instant changedAt;

  @Column(name = "changed_by", nullable = false, length = 64)
  private @Nullable String changedBy;

  @Column(name = "reason", nullable = false, length = 255)
  private @Nullable String reason;
}
