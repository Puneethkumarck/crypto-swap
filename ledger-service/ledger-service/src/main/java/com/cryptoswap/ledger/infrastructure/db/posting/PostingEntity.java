package com.cryptoswap.ledger.infrastructure.db.posting;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "posting")
@Getter
@Setter
@NoArgsConstructor
public class PostingEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, unique = true, length = 36)
  private @Nullable UUID publicId;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  // Null for a deposit no Exchange holds, which names its Deposit Address instead (ADR-0014).
  @Column(name = "exchange_id", length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "deposit_address", length = 128)
  private @Nullable String depositAddress;

  @Column(nullable = false, unique = true, length = 128)
  private @Nullable String reference;

  @Column(nullable = false)
  private @Nullable String description;

  @Column(nullable = false, length = 64)
  private @Nullable String fingerprint;

  @Column(name = "posted_at", nullable = false)
  private @Nullable Instant postedAt;

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
  @JoinColumn(name = "posting_id", nullable = false, updatable = false)
  @OrderBy("line")
  private List<PostingEntryEntity> entries = new ArrayList<>();
}
