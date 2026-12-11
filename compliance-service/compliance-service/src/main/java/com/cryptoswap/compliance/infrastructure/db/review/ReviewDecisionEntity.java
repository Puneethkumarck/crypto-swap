package com.cryptoswap.compliance.infrastructure.db.review;

import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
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
@Table(name = "review_decision")
@Getter
@Setter
@NoArgsConstructor
public class ReviewDecisionEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, unique = true, length = 36)
  private @Nullable UUID publicId;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", nullable = false, length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "idempotency_key", nullable = false, length = 36)
  private @Nullable String idempotencyKey;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable ReviewOutcome outcome;

  @Column(nullable = false, length = 128)
  private @Nullable String operator;

  @Column(name = "decided_at", nullable = false)
  private @Nullable Instant decidedAt;

  @Column(name = "deposit_reference", length = 128)
  private @Nullable String depositReference;
}
