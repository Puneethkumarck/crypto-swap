package com.cryptoswap.compliance.infrastructure.db;

import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.Decision;
import com.cryptoswap.compliance.domain.screening.ScreeningResult;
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
import org.hibernate.annotations.UuidGenerator;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "address_screening")
@Getter
@Setter
@NoArgsConstructor
public class AddressScreeningEntity {

  @Id
  @UuidGenerator(style = UuidGenerator.Style.TIME)
  private @Nullable UUID id;

  @Column(name = "exchange_id", nullable = false)
  private @Nullable UUID exchangeId;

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
