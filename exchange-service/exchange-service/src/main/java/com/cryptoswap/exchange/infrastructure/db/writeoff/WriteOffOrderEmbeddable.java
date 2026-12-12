package com.cryptoswap.exchange.infrastructure.db.writeoff;

import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOffAction;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.jspecify.annotations.Nullable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class WriteOffOrderEmbeddable {

  @Column(name = "idempotency_key", nullable = false, length = 36)
  private @Nullable String idempotencyKey;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, length = 16)
  private @Nullable WriteOffAction action;

  @Column(name = "reason", nullable = false, length = 255)
  private @Nullable String reason;

  @Column(name = "requested_by", nullable = false, length = 64)
  private @Nullable String requestedBy;
}
