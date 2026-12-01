package com.cryptoswap.custody.infrastructure.db.deposit;

import com.cryptoswap.custody.domain.common.model.Asset;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "deposit")
@Getter
@Setter
@NoArgsConstructor
public class DepositEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @Column(name = "transfer_id", nullable = false)
  private @Nullable String transferId;

  @Column(name = "address", nullable = false)
  private @Nullable String address;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", length = 36)
  private @Nullable UUID exchangeId;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false)
  private @Nullable Asset asset;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Column(name = "transaction_hash", nullable = false)
  private @Nullable String transactionHash;

  @Column(name = "confirmations", nullable = false)
  private int confirmations;

  @Column(name = "first_seen_at", nullable = false)
  private @Nullable Instant firstSeenAt;

  @Column(name = "updated_at", nullable = false)
  private @Nullable Instant updatedAt;

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
