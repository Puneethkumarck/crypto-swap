package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

// A row of exchange_search_view: what the Ops Console's search lists of an Exchange (#36). Read-only; the Exchange
// is written only through ExchangeEntity. The view holds no action secret hash, email or idempotency key. The
// builder is for tests, which build a row without a database.
@Entity
@Immutable
@Table(name = "exchange_search_view")
@Getter
@NoArgsConstructor
@AllArgsConstructor(access = lombok.AccessLevel.PRIVATE)
@Builder
public class ExchangeSearchViewEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, length = 36)
  private @Nullable UUID publicId;

  @Enumerated(EnumType.STRING)
  @Column(name = "stage", nullable = false, length = 32)
  private Exchange.@Nullable Stage stage;

  @Enumerated(EnumType.STRING)
  @Column(name = "send_asset", nullable = false, length = 16)
  private @Nullable Asset sendAsset;

  @Enumerated(EnumType.STRING)
  @Column(name = "receive_asset", nullable = false, length = 16)
  private @Nullable Asset receiveAsset;

  @Column(name = "send_amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal sendAmount;

  @Column(name = "receive_amount", nullable = false, precision = 38, scale = 18)
  private @Nullable BigDecimal receiveAmount;

  @Column(name = "deposit_address", nullable = false, length = 128)
  private @Nullable String depositAddress;

  @Column(name = "recipient_address", nullable = false, length = 128)
  private @Nullable String recipientAddress;

  @Column(name = "refund_address", length = 128)
  private @Nullable String refundAddress;

  @Column(name = "deposit_transaction_hash", length = 128)
  private @Nullable String depositTransactionHash;

  @Column(name = "created_at", nullable = false)
  private @Nullable Instant createdAt;
}
