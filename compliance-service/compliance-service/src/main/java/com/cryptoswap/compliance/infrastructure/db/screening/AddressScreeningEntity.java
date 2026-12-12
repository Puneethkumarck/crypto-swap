package com.cryptoswap.compliance.infrastructure.db.screening;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "address_screening")
@Getter
@Setter
@NoArgsConstructor
public class AddressScreeningEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, unique = true, length = 36)
  private @Nullable UUID publicId;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", length = 36)
  private @Nullable UUID exchangeId;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "unassigned_deposit_id", length = 36)
  private @Nullable UUID unassignedDepositId;

  @Column(length = 128)
  private @Nullable String reference;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable Asset asset;

  @Column(nullable = false)
  private @Nullable String address;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable ScreeningResult result;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private @Nullable Decision decision;

  @Column(name = "screened_at", nullable = false)
  private @Nullable Instant screenedAt;
}
