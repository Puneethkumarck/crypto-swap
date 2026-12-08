package com.cryptoswap.exchange.infrastructure.db.operatoraction;

import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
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
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Immutable
@Table(name = "exchange_operator_action")
@Getter
@Setter
@NoArgsConstructor
public class OperatorActionEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Column(name = "operator", nullable = false, length = 64)
  private @Nullable String operator;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, length = 32)
  private @Nullable OperatorActionType action;

  @Enumerated(EnumType.STRING)
  @Column(name = "subject_type", nullable = false, length = 32)
  private @Nullable SubjectType subjectType;

  @Column(name = "subject", nullable = false, length = 64)
  private @Nullable String subject;

  @Column(name = "reason", nullable = false, length = 255)
  private @Nullable String reason;

  @Column(name = "acted_at", nullable = false)
  private @Nullable Instant actedAt;

  @Column(name = "idempotency_key", length = 36)
  private @Nullable String idempotencyKey;
}
