package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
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
@Table(name = "deposit_address")
@Getter
@Setter
@NoArgsConstructor
public class DepositAddressEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false)
  private @Nullable Asset asset;

  @Column(name = "address")
  private @Nullable String address;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "claimed_until")
  private @Nullable Instant claimedUntil;

  @Column(name = "issued_at")
  private @Nullable Instant issuedAt;

  @Column(name = "assigned_at")
  private @Nullable Instant assignedAt;

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
