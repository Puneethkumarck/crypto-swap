package com.cryptoswap.compliance.infrastructure.db.review;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "kyc_document")
@Getter
@Setter
@NoArgsConstructor
public class KycDocumentEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(length = 36)
  private @Nullable UUID id;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "public_id", nullable = false, unique = true, length = 36)
  private @Nullable UUID publicId;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", nullable = false, length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "idempotency_key", nullable = false, length = 36)
  private @Nullable String idempotencyKey;

  @Column(name = "document_reference", nullable = false, length = 256)
  private @Nullable String documentReference;

  @Column(nullable = false, length = 128)
  private @Nullable String operator;

  @Column(name = "linked_at", nullable = false)
  private @Nullable Instant linkedAt;
}
