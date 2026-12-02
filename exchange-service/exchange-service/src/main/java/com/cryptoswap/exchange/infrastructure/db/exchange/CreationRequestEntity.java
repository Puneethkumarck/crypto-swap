package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.Channel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Table(name = "exchange_creation_request")
@Getter
@Setter
@NoArgsConstructor
public class CreationRequestEntity {

  @Id
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "id", nullable = false, length = 36)
  private @Nullable UUID id;

  @Enumerated(EnumType.STRING)
  @Column(name = "channel", nullable = false, length = 16)
  private @Nullable Channel channel;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "idempotency_key", nullable = false, length = 36)
  private @Nullable UUID idempotencyKey;

  @Column(name = "payload_hash", nullable = false, length = 64)
  private @Nullable String payloadHash;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", nullable = false, length = 36)
  private @Nullable UUID exchangeId;
}
