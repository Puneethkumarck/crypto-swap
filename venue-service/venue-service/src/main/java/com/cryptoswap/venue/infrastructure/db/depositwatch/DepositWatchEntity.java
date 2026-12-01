package com.cryptoswap.venue.infrastructure.db.depositwatch;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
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
@Table(name = "deposit_watch")
@Getter
@Setter
@NoArgsConstructor
public class DepositWatchEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", nullable = false, length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "idempotency_reference", nullable = false, length = 64)
  private @Nullable String idempotencyReference;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false, length = 16)
  private @Nullable Asset asset;

  @Column(name = "transaction_hash", nullable = false, length = 128)
  private @Nullable String transactionHash;

  // The last entry of the history, kept in its own column so the poll can find open watches.
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private DepositWatch.@Nullable Status status;

  @Column(name = "requested_at", nullable = false)
  private @Nullable Instant requestedAt;

  @Column(name = "credited_amount", precision = 38, scale = 18)
  private @Nullable BigDecimal creditedAmount;

  @Column(name = "credited_at")
  private @Nullable Instant creditedAt;

  @Column(name = "failed_checks", nullable = false)
  private int failedChecks;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "deposit_watch_status_history", joinColumns = @JoinColumn(name = "deposit_watch_id"))
  @OrderColumn(name = "position")
  private List<StatusHistoryEmbeddable> statusHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
