package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class ExtraDepositEmbeddable {

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, length = 16)
  private ExtraDeposit.@Nullable Kind kind;

  @Column(name = "transfer_id", nullable = false, length = 128)
  private @Nullable String transferId;

  @Column(name = "transaction_hash", nullable = false, length = 128)
  private @Nullable String transactionHash;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false, length = 16)
  private @Nullable Asset asset;

  @Column(name = "confirmations", nullable = false)
  private int confirmations;

  @Column(name = "required_confirmations", nullable = false)
  private int requiredConfirmations;

  @Column(name = "below_minimum", nullable = false)
  private boolean belowMinimum;

  @Column(name = "first_seen_at", nullable = false)
  private @Nullable Instant firstSeenAt;

  @Column(name = "dropped_at")
  private @Nullable Instant droppedAt;

  @Column(name = "result_delayed", nullable = false)
  private boolean delayed;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 40)
  private ExtraDeposit.@Nullable Status status;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "deposit_return")
  private @Nullable ExtraDepositReturnJson depositReturn;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "orders", nullable = false)
  private @Nullable List<ExtraDepositOrderJson> orders;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "status_history", nullable = false)
  private @Nullable List<ExtraDepositHistoryJson> statusHistory;

  @Column(name = "held_on", length = 128)
  private @Nullable String heldOn;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "review_actions", nullable = false)
  private @Nullable List<CooldownReviewActionJson> reviewActions;

  @Column(name = "awaiting_address_since")
  private @Nullable Instant awaitingAddressSince;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "holding_move")
  private @Nullable ExtraDepositHoldingTransferJson holdingMove;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "holding_refund")
  private @Nullable ExtraDepositHoldingTransferJson holdingRefund;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "refund_screening")
  private @Nullable RefundScreeningJson refundScreening;
}
