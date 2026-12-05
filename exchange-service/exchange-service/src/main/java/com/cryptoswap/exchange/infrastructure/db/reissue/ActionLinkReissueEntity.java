package com.cryptoswap.exchange.infrastructure.db.reissue;

import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

// One reissue of an Exchange's action link (#43): inserted when ordered, its outcome written once.
@Entity
@Table(name = "exchange_action_link_reissue")
@Getter
@Setter
@NoArgsConstructor
public class ActionLinkReissueEntity {

  @EmbeddedId
  private @Nullable ActionLinkReissueKey key;

  @Column(name = "email", nullable = false, length = 254)
  private @Nullable String email;

  @Column(name = "reason", nullable = false, length = 255)
  private @Nullable String reason;

  @Column(name = "requested_at", nullable = false)
  private @Nullable Instant requestedAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "outcome", length = 16)
  private @Nullable NoticeOutcome outcome;

  @Column(name = "message_id", length = 64)
  private @Nullable String messageId;

  @Column(name = "settled_at")
  private @Nullable Instant settledAt;
}
