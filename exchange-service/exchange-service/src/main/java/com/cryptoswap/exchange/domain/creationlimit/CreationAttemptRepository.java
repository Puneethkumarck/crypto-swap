package com.cryptoswap.exchange.domain.creationlimit;

import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import java.time.Instant;

// The creation attempts each IP key made, for the rate limit (ADR-0027).
public interface CreationAttemptRepository {

  // Records an attempt and commits it before returning, so a count made afterwards on any instance sees it.
  void record(IpKey ipKey, Instant attemptedAt);

  // How many attempts the key made after the instant.
  long countAfter(IpKey ipKey, Instant after);

  // Deletes every attempt made before the instant, of any key, and says how many.
  long deleteBefore(Instant before);
}
