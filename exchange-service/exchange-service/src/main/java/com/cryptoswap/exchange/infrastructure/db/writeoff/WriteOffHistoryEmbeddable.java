package com.cryptoswap.exchange.infrastructure.db.writeoff;

import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.jspecify.annotations.Nullable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class WriteOffHistoryEmbeddable {

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 32)
  private WriteOff.@Nullable Status status;

  @Column(name = "changed_at", nullable = false)
  private @Nullable Instant changedAt;

  @Column(name = "changed_by", nullable = false, length = 64)
  private @Nullable String changedBy;

  @Column(name = "reason", length = 1024)
  private @Nullable String reason;
}
