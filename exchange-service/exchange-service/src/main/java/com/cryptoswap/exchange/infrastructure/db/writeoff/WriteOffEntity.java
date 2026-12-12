package com.cryptoswap.exchange.infrastructure.db.writeoff;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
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
@Table(name = "exchange_write_off")
@Getter
@Setter
@NoArgsConstructor
public class WriteOffEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Column(name = "origin", nullable = false, length = 128)
  private @Nullable String origin;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "deposit_address", length = 128)
  private @Nullable String depositAddress;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false, length = 16)
  private @Nullable Asset asset;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "credited_account", nullable = false, length = 32)
  private @Nullable LedgerAccount creditedAccount;

  @Column(name = "reason", nullable = false, length = 255)
  private @Nullable String reason;

  @Column(name = "created_at", nullable = false)
  private @Nullable Instant createdAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 32)
  private WriteOff.@Nullable Status status;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_write_off_order", joinColumns = @JoinColumn(name = "write_off_id"))
  @OrderColumn(name = "position")
  private List<WriteOffOrderEmbeddable> orders = new ArrayList<>();

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_write_off_history", joinColumns = @JoinColumn(name = "write_off_id"))
  @OrderColumn(name = "position")
  private List<WriteOffHistoryEmbeddable> statusHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
