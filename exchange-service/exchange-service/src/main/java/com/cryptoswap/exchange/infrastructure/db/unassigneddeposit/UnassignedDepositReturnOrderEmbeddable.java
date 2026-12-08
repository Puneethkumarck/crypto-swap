package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.jspecify.annotations.Nullable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class UnassignedDepositReturnOrderEmbeddable {

  @Column(name = "idempotency_key", nullable = false, length = 36)
  private @Nullable String idempotencyKey;

  @Column(name = "destination_address", nullable = false, length = 128)
  private @Nullable String destinationAddress;

  @Column(name = "reason", nullable = false, length = 255)
  private @Nullable String reason;

  @Column(name = "requested_by", nullable = false, length = 64)
  private @Nullable String requestedBy;
}
