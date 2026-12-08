package com.cryptoswap.exchange.domain.creationlimit;

import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import java.time.Instant;

public interface CreationAttemptRepository {

  void record(IpKey ipKey, Instant attemptedAt);

  long countAfter(IpKey ipKey, Instant after);

  long deleteBefore(Instant before);
}
