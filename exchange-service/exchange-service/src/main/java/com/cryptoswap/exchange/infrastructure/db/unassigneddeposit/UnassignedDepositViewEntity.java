package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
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

// A row of exchange_unassigned_deposit_view: an unassigned deposit and when its status last changed. Read-only; the
// deposit is written only through UnassignedDepositEntity.
@Entity
@Immutable
@Table(name = "exchange_unassigned_deposit_view")
@Getter
@NoArgsConstructor
public class UnassignedDepositViewEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Column(name = "transfer_id", nullable = false)
  private @Nullable String transferId;

  @Column(name = "deposit_address", nullable = false)
  private @Nullable String depositAddress;

  @Column(name = "transaction_hash", nullable = false)
  private @Nullable String transactionHash;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false)
  private @Nullable Asset asset;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Column(name = "confirmations", nullable = false)
  private int confirmations;

  @Column(name = "required_confirmations", nullable = false)
  private int requiredConfirmations;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private UnassignedDeposit.@Nullable Status status;

  @Column(name = "first_seen_at", nullable = false)
  private @Nullable Instant firstSeenAt;

  @Column(name = "dropped_at")
  private @Nullable Instant droppedAt;

  @Column(name = "status_changed_at", nullable = false)
  private @Nullable Instant statusChangedAt;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "deposit_return")
  private @Nullable DepositReturnJson depositReturn;
}
