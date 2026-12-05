package com.cryptoswap.exchange.infrastructure.db.notice;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

// One notice an Exchange was sent, or could not be sent to its recipient (#41); written once.
@Entity
@Table(name = "exchange_notice")
@Getter
@Setter
@NoArgsConstructor
public class NoticeEntity {

  @EmbeddedId
  private @Nullable NoticeKey key;

  @Column(name = "outcome", nullable = false, length = 16)
  private @Nullable String outcome;

  @Column(name = "message_id", length = 64)
  private @Nullable String messageId;

  @Column(name = "recorded_at", nullable = false)
  private @Nullable Instant recordedAt;
}
