package com.cryptoswap.exchange.infrastructure.db.reissue;

import com.cryptoswap.exchange.domain.notice.model.core.NoticeOutcome;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ActionLinkReissueJpaRepository extends JpaRepository<ActionLinkReissueEntity, ActionLinkReissueKey> {

  // Writes the outcome of a reissue that has none, so two retries that both sent settle it once: the first wins.
  // Returns the rows written, 0 when it was already settled.
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("""
    update ActionLinkReissueEntity reissue
    set reissue.outcome = :outcome, reissue.messageId = :messageId, reissue.settledAt = :settledAt
    where reissue.key = :key and reissue.outcome is null
    """)
  int settleOnce(@Param("key") ActionLinkReissueKey key, @Param("outcome") NoticeOutcome outcome,
    @Param("messageId") @Nullable String messageId, @Param("settledAt") Instant settledAt);
}
