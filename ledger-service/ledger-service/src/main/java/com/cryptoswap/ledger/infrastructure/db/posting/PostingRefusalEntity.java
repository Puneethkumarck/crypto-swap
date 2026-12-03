package com.cryptoswap.ledger.infrastructure.db.posting;

import com.cryptoswap.ledger.domain.posting.model.core.RefusalReason;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "posting_refusal")
@Getter
@Setter
@NoArgsConstructor
public class PostingRefusalEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  // Null for a deposit no Exchange holds, which names its Deposit Address instead (ADR-0014).
  @Column(name = "exchange_id", length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "deposit_address", length = 128)
  private @Nullable String depositAddress;

  @Column(nullable = false, unique = true, length = 128)
  private @Nullable String reference;

  @Column(nullable = false, length = 64)
  private @Nullable String fingerprint;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable RefusalReason reason;

  @Column(name = "refused_at", nullable = false)
  private @Nullable Instant refusedAt;
}
