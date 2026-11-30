package com.cryptoswap.custody.infrastructure.db.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

// One row per Asset, locked while an assignment of that Asset runs.
@Entity
@Table(name = "deposit_address_pool")
@Getter
@NoArgsConstructor
public class DepositAddressPoolEntity {

  @Id
  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false)
  private @Nullable Asset asset;
}
