package com.cryptoswap.exchange.infrastructure.db.actiontoken;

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

// The hash of one action token made for an Exchange (ADR-0009, #41); written once, never the token.
@Entity
@Table(name = "exchange_action_token")
@Getter
@Setter
@NoArgsConstructor
public class ActionTokenEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", nullable = false, length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "token_hash", nullable = false, length = 64)
  private @Nullable String tokenHash;

  @Column(name = "purpose", nullable = false, length = 32)
  private @Nullable String purpose;

  @Column(name = "issued_at", nullable = false)
  private @Nullable Instant issuedAt;
}
