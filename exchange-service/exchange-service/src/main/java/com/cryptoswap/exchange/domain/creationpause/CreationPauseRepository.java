package com.cryptoswap.exchange.domain.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CreationPauseRepository {

  Optional<CreationPause> findByScope(CreationScope scope);

  List<CreationPause> findByScopes(Collection<CreationScope> scopes);

  List<CreationPause> findPaused();

  // Throws ConcurrentChangeException when another change to the same scope was kept first.
  CreationPause save(CreationPause pause);
}
