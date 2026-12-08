package com.cryptoswap.exchange.infrastructure.db.creationpause;

import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Immutable
@Table(name = "exchange_creation_pause_view")
@Getter
@NoArgsConstructor
public class CreationPauseViewEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @Column(name = "scope", nullable = false, length = 16)
  private @Nullable String scope;

  @Column(name = "scope_order", nullable = false)
  private int scopeOrder;

  @Column(name = "paused_by", nullable = false, length = 64)
  private @Nullable String pausedBy;

  @Column(name = "reason", nullable = false, length = 255)
  private @Nullable String reason;

  @Column(name = "paused_at", nullable = false)
  private @Nullable Instant pausedAt;
}
