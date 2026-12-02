package com.cryptoswap.custody.infrastructure.db.transfer;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferPurpose;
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
@Table(name = "transfer")
@Getter
@Setter
@NoArgsConstructor
public class TransferEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Column(name = "idempotency_reference", nullable = false, length = 64)
  private @Nullable String idempotencyReference;

  @Enumerated(EnumType.STRING)
  @Column(name = "purpose", nullable = false, length = 32)
  private @Nullable TransferPurpose purpose;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", length = 36)
  private @Nullable UUID exchangeId;

  @Enumerated(EnumType.STRING)
  @Column(name = "asset", nullable = false, length = 16)
  private @Nullable Asset asset;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Column(name = "destination_address", length = 128)
  private @Nullable String destinationAddress;

  @Column(name = "deposit_transfer_id", length = 128)
  private @Nullable String depositTransferId;

  @Column(name = "deposit_address", length = 128)
  private @Nullable String depositAddress;

  @Column(name = "returned_deposit_transfer_id", length = 128)
  private @Nullable String returnedDepositTransferId;

  // The last entry of the history, kept in its own column for queries by status.
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 32)
  private Transfer.@Nullable Status status;

  @Column(name = "requested_at", nullable = false)
  private @Nullable Instant requestedAt;

  @Column(name = "claimed_until")
  private @Nullable Instant claimedUntil;

  @Column(name = "send_attempted_at")
  private @Nullable Instant sendAttemptedAt;

  @Column(name = "pending_approval_id", length = 128)
  private @Nullable String pendingApprovalId;

  @Column(name = "vendor_transfer_id", length = 128)
  private @Nullable String vendorTransferId;

  @Column(name = "sent_to_address", length = 128)
  private @Nullable String sentToAddress;

  @Column(name = "transaction_hash", length = 128)
  private @Nullable String transactionHash;

  @Column(name = "network_fee", precision = 38, scale = 18)
  private @Nullable BigDecimal networkFee;

  @Enumerated(EnumType.STRING)
  @Column(name = "network_fee_asset", length = 16)
  private @Nullable Asset networkFeeAsset;

  @Column(name = "failure_reason", length = Transfer.MAX_REASON_LENGTH)
  private @Nullable String failureReason;

  @Column(name = "accepted_at")
  private @Nullable Instant acceptedAt;

  @Column(name = "overdue_alerted_at")
  private @Nullable Instant overdueAlertedAt;

  @Column(name = "overdue_alert_attempts", nullable = false)
  private int overdueAlertAttempts;

  @Column(name = "settled_at")
  private @Nullable Instant settledAt;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "transfer_status_history", joinColumns = @JoinColumn(name = "transfer_id"))
  @OrderColumn(name = "position")
  private List<TransferStatusHistoryEmbeddable> statusHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
