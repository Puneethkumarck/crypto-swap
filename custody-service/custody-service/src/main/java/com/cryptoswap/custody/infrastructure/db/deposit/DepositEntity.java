package com.cryptoswap.custody.infrastructure.db.deposit;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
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
@Table(name = "deposit")
@Getter
@Setter
@NoArgsConstructor
public class DepositEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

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

  @Column(name = "required_confirmations")
  private @Nullable Integer requiredConfirmations;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private Deposit.@Nullable Status status;

  @Column(name = "first_seen_at", nullable = false)
  private @Nullable Instant firstSeenAt;

  @Column(name = "updated_at", nullable = false)
  private @Nullable Instant updatedAt;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "deposit_status_history", joinColumns = @JoinColumn(name = "deposit_id"))
  @OrderColumn(name = "position")
  private List<DepositStatusHistoryEmbeddable> statusHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
