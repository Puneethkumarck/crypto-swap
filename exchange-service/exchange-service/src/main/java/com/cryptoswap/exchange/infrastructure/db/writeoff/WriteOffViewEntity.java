package com.cryptoswap.exchange.infrastructure.db.writeoff;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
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
@Table(name = "exchange_write_off_view")
@Getter
@NoArgsConstructor
public class WriteOffViewEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Column(name = "origin", nullable = false)
  private @Nullable String origin;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id")
  private @Nullable UUID exchangeId;

  @Column(name = "deposit_address")
  private @Nullable String depositAddress;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false)
  private @Nullable Asset asset;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "credited_account", nullable = false)
  private @Nullable LedgerAccount creditedAccount;

  @Column(name = "reason", nullable = false)
  private @Nullable String reason;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private WriteOff.@Nullable Status status;

  @Column(name = "created_at", nullable = false)
  private @Nullable Instant createdAt;

  @Column(name = "status_changed_at", nullable = false)
  private @Nullable Instant statusChangedAt;

  @Column(name = "posting_retries", nullable = false)
  private long postingRetries;
}
