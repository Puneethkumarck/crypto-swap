package com.cryptoswap.exchange.infrastructure.db.creationlimit;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

// One creation attempt of an IP key (ADR-0027); written once, then counted and deleted.
@Entity
@Table(name = "exchange_creation_attempt")
@Getter
@Setter
@NoArgsConstructor
public class CreationAttemptEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @Column(name = "ip_key", nullable = false, length = 64)
  private @Nullable String ipKey;

  @Column(name = "attempted_at", nullable = false)
  private @Nullable Instant attemptedAt;
}
