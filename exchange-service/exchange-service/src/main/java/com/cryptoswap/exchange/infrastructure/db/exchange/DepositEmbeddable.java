package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.jspecify.annotations.Nullable;

// The deposit an Exchange recorded, in the deposit_* columns of its row. Hibernate reads a row whose deposit
// columns are all null as no deposit.
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class DepositEmbeddable {

  @Column(name = "deposit_transfer_id", length = 64)
  private @Nullable String transferId;

  @Column(name = "deposit_transaction_hash", length = 128)
  private @Nullable String transactionHash;

  @Column(name = "deposit_amount", precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "deposit_asset", length = 16)
  private @Nullable Asset asset;

  @Column(name = "deposit_confirmations")
  private @Nullable Integer confirmations;

  @Column(name = "deposit_required_confirmations")
  private @Nullable Integer requiredConfirmations;
}
