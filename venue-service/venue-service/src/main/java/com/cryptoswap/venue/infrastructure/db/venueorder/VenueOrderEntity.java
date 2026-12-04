package com.cryptoswap.venue.infrastructure.db.venueorder;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.venueorder.model.core.VenueOrder;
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
@Table(name = "venue_order")
@Getter
@Setter
@NoArgsConstructor
public class VenueOrderEntity {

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
  @Column(name = "send_asset", nullable = false, length = 16)
  private @Nullable Asset sendAsset;

  @Column(name = "amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "receive_asset", nullable = false, length = 16)
  private @Nullable Asset receiveAsset;

  // The last entry of the history, kept in its own column.
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private VenueOrder.@Nullable Status status;

  @Column(name = "requested_at", nullable = false)
  private @Nullable Instant requestedAt;

  @Column(name = "claimed_until")
  private @Nullable Instant claimedUntil;

  @Column(name = "placement_attempted_at")
  private @Nullable Instant placementAttemptedAt;

  @Column(name = "venue_order_reference", length = 64)
  private @Nullable String venueOrderReference;

  @Column(name = "sold", precision = 38, scale = 18)
  private @Nullable BigDecimal sold;

  @Column(name = "proceeds", precision = 38, scale = 18)
  private @Nullable BigDecimal proceeds;

  @Column(name = "venue_fee", precision = 38, scale = 18)
  private @Nullable BigDecimal venueFee;

  @Column(name = "tradable_remainder", precision = 38, scale = 18)
  private @Nullable BigDecimal tradableRemainder;

  @Column(name = "failure_reason", length = 255)
  private @Nullable String failureReason;

  @Column(name = "settled_at")
  private @Nullable Instant settledAt;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "venue_order_status_history", joinColumns = @JoinColumn(name = "venue_order_id"))
  @OrderColumn(name = "position")
  private List<VenueOrderStatusHistoryEmbeddable> statusHistory = new ArrayList<>();

  @Version
  @Column(name = "version", nullable = false)
  private @Nullable Long version;
}
