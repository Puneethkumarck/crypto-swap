package com.cryptoswap.venue.domain.depositwatch;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepositWatchRepository {

  Optional<DepositWatch> findById(UUID id);

  Optional<DepositWatch> findByReference(String idempotencyReference);

  // The open watches requested longest ago, at most limit of them.
  List<UUID> findWatching(int limit);

  // Throws DepositWatchRaceException when another watch took the reference meanwhile.
  DepositWatch save(DepositWatch watch);
}
