package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.jspecify.annotations.Nullable;

// One row of an unassigned deposit's history. The time is stored as an instant; the domain reads it back in UTC.
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class UnassignedDepositHistoryEmbeddable {

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 32)
  private UnassignedDeposit.@Nullable Status status;

  @Column(name = "changed_at", nullable = false)
  private @Nullable Instant changedAt;

  @Column(name = "changed_by", nullable = false, length = 64)
  private @Nullable String changedBy;

  @Column(name = "reason", length = 1024)
  private @Nullable String reason;
}
