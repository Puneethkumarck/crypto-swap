package com.cryptoswap.venue.domain.depositwatch;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface DepositWatchRepository {

  Optional<DepositWatch> findById(UUID id);

  Optional<DepositWatch> findByReference(String idempotencyReference);

  // At most limit open watches after the one given, or from the first when none is, in the order
  // they were opened.
  List<UUID> findWatchingAfter(@Nullable UUID after, int limit);

  // Throws DepositWatchRaceException when another watch took the reference meanwhile.
  DepositWatch save(DepositWatch watch);
}
