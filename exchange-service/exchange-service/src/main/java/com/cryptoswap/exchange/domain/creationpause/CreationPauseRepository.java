package com.cryptoswap.exchange.domain.creationpause;

import com.cryptoswap.exchange.domain.creationpause.model.CreationPausePage;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.creationpause.model.query.ListCreationPausesQuery;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CreationPauseRepository {

  Optional<CreationPause> findByScope(CreationScope scope);

  List<CreationPause> findByScopes(Collection<CreationScope> scopes);

  // The scopes paused now, all pairs first and then the pairs by reference.
  CreationPausePage findPaused(ListCreationPausesQuery query);

  // Throws ConcurrentChangeException when another change to the same scope was kept first.
  CreationPause save(CreationPause pause);
}
