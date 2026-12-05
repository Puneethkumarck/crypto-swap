package com.cryptoswap.exchange.infrastructure.db.creationlimit;

import com.cryptoswap.exchange.domain.creationlimit.CreationAttemptRepository;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.RequiredArgsConstructor;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Each attempt is written in a transaction of its own, which commits before the caller counts: that is what keeps
// racing attempts from passing the rate limit together (CreationLimiter).
@Component
@RequiredArgsConstructor
public class CreationAttemptRepositoryAdapter implements CreationAttemptRepository {

  private final CreationAttemptJpaRepository attempts;

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(IpKey ipKey, Instant attemptedAt) {
    var attempt = new CreationAttemptEntity();
    attempt.setId(UuidCreator.getTimeOrderedEpoch());
    attempt.setIpKey(ipKey.value());
    attempt.setAttemptedAt(attemptedAt.truncatedTo(ChronoUnit.MICROS));
    attempts.save(attempt);
  }

  @Override
  @Transactional(readOnly = true)
  public long countAfter(IpKey ipKey, Instant after) {
    return attempts.countByIpKeyAndAttemptedAtAfter(ipKey.value(), after);
  }

  @Override
  @Transactional
  public long deleteBefore(Instant before) {
    return attempts.deleteAttemptedBefore(before);
  }
}
