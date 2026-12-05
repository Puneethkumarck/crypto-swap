package com.cryptoswap.exchange.infrastructure.db.notice;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.io.Serializable;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

// A notice's key: its Exchange's internal id and its kind, one notice of each kind per Exchange.
@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor
@AllArgsConstructor
public class NoticeKey implements Serializable {

  private static final long serialVersionUID = 1L;

  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "exchange_id", nullable = false, length = 36)
  private @Nullable UUID exchangeId;

  @Column(name = "kind", nullable = false, length = 32)
  private @Nullable String kind;
}
