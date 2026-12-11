package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "exchange_unassigned_deposit")
@Getter
@Setter
@NoArgsConstructor
public class UnassignedDepositEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Column(name = "deposit_key", nullable = false, length = 40)
  private @Nullable String depositKey;

  @Column(name = "transfer_id", nullable = false, length = 128)
  private @Nullable String transferId;

  @Column(name = "deposit_address", nullable = false, length = 128)
  private @Nullable String depositAddress;

  @Column(name = "transaction_hash", nullable = false, length = 255)
  private @Nullable String transactionHash;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false, length = 16)
  private @Nullable Asset asset;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Column(name = "confirmations", nullable = false)
  private int confirmations;

  @Column(name = "required_confirmations", nullable = false)
  private int requiredConfirmations;

  @Column(name = "first_seen_at", nullable = false)
  private @Nullable Instant firstSeenAt;

  @Column(name = "dropped_at")
  private @Nullable Instant droppedAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 32)
  private UnassignedDeposit.@Nullable Status status;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "deposit_return")
  private @Nullable DepositReturnJson depositReturn;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_unassigned_deposit_return_order", joinColumns = @JoinColumn(name = "unassigned_deposit_id"))
  @OrderColumn(name = "position")
  private List<UnassignedDepositReturnOrderEmbeddable> returnOrders = new ArrayList<>();

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_unassigned_deposit_posting_retry", joinColumns = @JoinColumn(name = "unassigned_deposit_id"))
  @OrderColumn(name = "position")
  private List<UnassignedDepositPostingRetryEmbeddable> postingRetries = new ArrayList<>();

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_unassigned_deposit_history", joinColumns = @JoinColumn(name = "unassigned_deposit_id"))
  @OrderColumn(name = "position")
  private List<UnassignedDepositHistoryEmbeddable> statusHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
