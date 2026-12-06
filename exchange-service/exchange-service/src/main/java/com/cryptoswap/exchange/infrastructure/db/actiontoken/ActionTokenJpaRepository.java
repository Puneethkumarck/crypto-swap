package com.cryptoswap.exchange.infrastructure.db.actiontoken;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ActionTokenJpaRepository extends JpaRepository<ActionTokenEntity, UUID> {

  @Query("""
    select token.tokenHash from ActionTokenEntity token
    where token.exchangeId = :exchangeId and token.issuedAt > :after
    """)
  List<String> findHashesIssuedAfter(@Param("exchangeId") UUID exchangeId, @Param("after") Instant after);
}
