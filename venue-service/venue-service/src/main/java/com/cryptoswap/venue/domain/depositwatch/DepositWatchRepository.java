package com.cryptoswap.venue.domain.depositwatch;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface DepositWatchRepository {

  Optional<DepositWatch> findById(UUID id);

  Optional<DepositWatch> findByReference(String idempotencyReference);

  List<UUID> findWatchingAfter(@Nullable UUID after, int limit);

  DepositWatch save(DepositWatch watch);
}
