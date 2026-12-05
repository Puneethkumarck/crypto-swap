package com.cryptoswap.exchange.infrastructure.db.creationlimit;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CreationAttemptJpaRepository extends JpaRepository<CreationAttemptEntity, UUID> {

  long countByIpKeyAndAttemptedAtAfter(String ipKey, Instant after);

  // One statement, not a load and a delete per row.
  @Modifying
  @Query("delete from CreationAttemptEntity attempt where attempt.attemptedAt < :before")
  int deleteAttemptedBefore(@Param("before") Instant before);
}
