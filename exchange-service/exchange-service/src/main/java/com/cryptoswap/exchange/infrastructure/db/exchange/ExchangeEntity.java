package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.estimate.model.core.Side;
import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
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
@Table(name = "exchange")
@Getter
@Setter
@NoArgsConstructor
public class ExchangeEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Enumerated(EnumType.STRING)
  @Column(name = "channel", nullable = false, length = 16)
  private @Nullable Channel channel;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "idempotency_key", nullable = false, length = 36)
  private @Nullable UUID idempotencyKey;

  @Enumerated(EnumType.STRING)
  @Column(name = "send_asset", nullable = false, length = 16)
  private @Nullable Asset sendAsset;

  @Enumerated(EnumType.STRING)
  @Column(name = "receive_asset", nullable = false, length = 16)
  private @Nullable Asset receiveAsset;

  @Enumerated(EnumType.STRING)
  @Column(name = "side", nullable = false, length = 16)
  private @Nullable Side side;

  @Column(name = "send_amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal sendAmount;

  @Column(name = "receive_amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal receiveAmount;

  @Column(name = "recipient_address", nullable = false, length = 128)
  private @Nullable String recipientAddress;

  @Column(name = "refund_address", length = 128)
  private @Nullable String refundAddress;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "refund_address_idempotency_key", length = 36)
  private @Nullable UUID refundAddressKey;

  @Column(name = "email", length = 254)
  private @Nullable String email;

  @Column(name = "action_secret_hash", nullable = false, length = 64)
  private @Nullable String actionSecretHash;

  @Column(name = "deposit_address", nullable = false, length = 128)
  private @Nullable String depositAddress;

  @Column(name = "deposit_deadline", nullable = false)
  private @Nullable Instant depositDeadline;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "deposit")
  private @Nullable DepositJson deposit;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "sweep")
  private @Nullable SweepJson sweep;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "venue_orders")
  private @Nullable List<VenueOrderJson> venueOrders;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "payout")
  private @Nullable PayoutJson payout;

  @Enumerated(EnumType.STRING)
  @Column(name = "refund_reason", length = 32)
  private @Nullable RefundReason refundReason;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "refund")
  private @Nullable RefundJson refund;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "holding_move")
  private @Nullable HoldingMoveJson holdingMove;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "approval")
  private @Nullable ApprovalJson approval;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "review")
  private @Nullable ReviewJson review;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "deposit_address_cooldown")
  private @Nullable DepositAddressCooldownJson depositAddressCooldown;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "refund_address_orders")
  private @Nullable List<RefundAddressOrderJson> refundAddressOrders;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "recovery_orders")
  private @Nullable List<OperatorRecoveryJson> recoveries;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "refused_postings")
  private @Nullable List<String> refusedPostings;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "venue_return")
  private @Nullable VenueReturnJson venueReturn;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "refund_screening")
  private @Nullable RefundScreeningJson refundScreening;

  @Column(name = "held_refund_address", length = 128)
  private @Nullable String heldRefundAddress;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "held_refund_address_orders")
  private @Nullable List<HeldRefundAddressOrderJson> heldRefundAddressOrders;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "deposit_candidates")
  private @Nullable List<SeenDepositJson> depositCandidates;

  @Column(name = "open_extra_deposits", nullable = false)
  private int openExtraDeposits;

  @Column(name = "refund_pending_extra_deposits", nullable = false)
  private int refundPendingExtraDeposits;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_extra_deposit", joinColumns = @JoinColumn(name = "exchange_id"))
  @OrderColumn(name = "position")
  private List<ExtraDepositEmbeddable> extraDeposits = new ArrayList<>();

  @Column(name = "creation_ip_key", length = 64)
  private @Nullable String creationIpKey;

  @Column(name = "created_at", nullable = false)
  private @Nullable Instant createdAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "stage", nullable = false, length = 32)
  private Exchange.@Nullable Stage stage;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "exchange_stage_history", joinColumns = @JoinColumn(name = "exchange_id"))
  @OrderColumn(name = "position")
  private List<StageHistoryEmbeddable> stageHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
